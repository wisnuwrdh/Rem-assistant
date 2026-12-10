package com.ecosystemku.assistant.data.network

import com.ecosystemku.assistant.data.local.ChatContextTraceCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDocumentToolTest {

    @Test
    fun readDocumentToolMapsToDocSearchAction() {
        val call = LlmToolCallDto(
            id = "call_doc_1",
            function = LlmToolCallFunctionDto(
                name = "read_document",
                arguments = """{"file":"audit.md","chunk":"2-3","query":"CAC"}"""
            )
        )
        val mapped = ToolCallMapper.mapToolCalls(listOf(call))
        assertEquals(1, mapped.searchActions.size)
        assertEquals("doc", mapped.searchActions[0].scope)
        assertEquals("file=audit.md;chunk=2-3;q=CAC", mapped.searchActions[0].query)
    }

    @Test
    fun toolsForContextIncludesReadDocumentOnlyWhenFlagged() {
        val withoutDocs = RemToolDefinitions.toolsForContext(
            isTemporary = false,
            includeManageSkill = false,
            includeReadDocument = false
        )
        assertFalse(withoutDocs.any { it.function.name == "read_document" })

        val withDocs = RemToolDefinitions.toolsForContext(
            isTemporary = false,
            includeManageSkill = false,
            includeReadDocument = true
        )
        assertTrue(withDocs.any { it.function.name == "read_document" })

        val tempWithDocs = RemToolDefinitions.toolsForContext(
            isTemporary = true,
            includeManageSkill = false,
            includeReadDocument = true
        )
        assertTrue(tempWithDocs.any { it.function.name == "read_document" })
        assertFalse(tempWithDocs.any { it.function.name == "manage_kronik" })
    }

    @Test
    fun sseTagParserSupportsDocSearchAliasesAndTraceLabel() {
        val parsed = SseTagParser.parseFinal("Cek dulu ya.\n[SEARCH:dokumen|file=laporan.json;q=margin]")
        assertEquals(1, parsed.searchActions.size)
        assertEquals("doc", parsed.searchActions[0].scope)
        assertEquals("file=laporan.json;q=margin", parsed.searchActions[0].query)

        val directDoc = SseTagParser.parseSearchPayload("doc|2-3")
        assertNotNull(directDoc)
        assertEquals("doc", directDoc?.scope)
        assertEquals("2-3", directDoc?.query)

        assertEquals("Dokumen", ChatContextTraceCodec.kindLabel("doc"))
    }
}
