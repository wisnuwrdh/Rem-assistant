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

    @Test
    fun sseTagParserStripsAndRecoversLeakedDsmlToolCalls() {
        val raw = """
            Bentar ya, Rem cek bagian berikutnya.
            < | DSML | calls>< | DSML | invoke name="tool_call">< | DSML | parameter name="arguments" string="true">{"file":"Riset Positioning Akun Skincare Threads.md","chunk":"7"}</ | DSML | parameter>< | DSML | parameter name="name" string="true">read_document</ | DSML | parameter></ | DSML | invoke></ | DSML | calls>
        """.trimIndent()

        val visible = SseTagParser.visibleTextDuringStream(raw)
        assertFalse(visible.contains("DSML"))
        assertFalse(visible.contains("read_document"))
        assertTrue(visible.contains("Bentar ya, Rem cek bagian berikutnya."))

        val parsed = SseTagParser.parseFinal(raw)
        assertEquals("Bentar ya, Rem cek bagian berikutnya.", parsed.cleanText)

        val leaked = SseTagParser.extractLeakedToolCalls(raw)
        assertEquals(1, leaked.size)
        assertEquals("read_document", leaked[0].function.name)
        val mapped = ToolCallMapper.mapToolCalls(leaked)
        assertEquals(1, mapped.searchActions.size)
        assertEquals("doc", mapped.searchActions[0].scope)
        assertTrue(mapped.searchActions[0].query.contains("Riset Positioning Akun Skincare Threads.md"))
        assertTrue(mapped.searchActions[0].query.contains("chunk=7"))
    }

    @Test
    fun sseTagParserStripsAndRecoversLeakedHarmonyAndXmlToolCalls() {
        val harmonyRaw = """
            Oke, sebentar Rem baca lanjutannya dulu.
            <|channel|>commentary
            to=functions.tool_call code
            <|constrain|>json
            {"name":"read_document","arguments":"{\"file\":\"Riset Positioning Akun Skincare Threads.md\",\"chunk\":\"4\"}"}
        """.trimIndent()

        val visible = SseTagParser.visibleTextDuringStream(harmonyRaw)
        assertFalse(visible.contains("<|channel|>"))
        assertFalse(visible.contains("to=functions"))
        assertFalse(visible.contains("read_document"))
        assertTrue(visible.contains("Oke, sebentar Rem baca lanjutannya dulu."))

        val recovered = SseTagParser.extractLeakedToolCalls(harmonyRaw)
        assertEquals(1, recovered.size)
        assertEquals("read_document", recovered[0].function.name)
        val mapped = ToolCallMapper.mapToolCalls(recovered)
        assertEquals(1, mapped.searchActions.size)
        assertEquals("doc", mapped.searchActions[0].scope)
        assertTrue(mapped.searchActions[0].query.contains("chunk=4"))

        val withAnalysisAndFinal =
            "<|channel|>analysis<|message|>Harus jawab ramah.<|end|><|start|>assistant<|channel|>final<|message|>Halo Tuan! x < 5 aman ya."
        val cleanedFinal = SseTagParser.stripLeakedModelMarkup(withAnalysisAndFinal)
        assertEquals("Halo Tuan! x < 5 aman ya.", cleanedFinal)

        val xmlRaw = """Tunggu sebentar.<tool_call>{"name":"read_document","arguments":{"file":"a.md","chunk":2}}</tool_call>"""
        assertEquals("Tunggu sebentar.", SseTagParser.parseFinal(xmlRaw).cleanText)
        assertEquals("read_document", SseTagParser.extractLeakedToolCalls(xmlRaw).single().function.name)
    }

    @Test
    fun chatSseClientPreservesDocBudgetAndDetectsContextLengthErrors() {
        val longDocContent = "A".repeat(20_000)
        val longChatContent = "B".repeat(20_000)
        val trimmed = ChatSseClient.trimConversationWindow(
            listOf(
                ChatTurnDto(role = "user", content = longDocContent, maxContentChars = 25_000),
                ChatTurnDto(role = "user", content = longChatContent)
            )
        )
        assertEquals(20_000, trimmed[0].content.length)
        assertEquals(4_500, trimmed[1].content.length)

        assertTrue(
            ChatSseClient.isContextLengthError(
                rawBody = """{"error":{"message":"This model's maximum context length is 32768 tokens"}}""",
                parsedMsg = null
            )
        )
        assertFalse(
            ChatSseClient.isContextLengthError(
                rawBody = """{"error":{"message":"Rate limit exceeded"}}""",
                parsedMsg = null
            )
        )
    }
}
