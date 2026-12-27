package com.ecosystemku.assistant.data.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatSseClientTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun trimConversationWindowDropsLeadingOrphanToolTurns() {
        val turns = listOf(
            ChatTurnDto(role = "user", content = "pesan 1"),
            ChatTurnDto(
                role = "assistant",
                content = "",
                tool_calls = listOf(
                    LlmToolCallDto(
                        id = "call_1",
                        function = LlmToolCallFunctionDto("search_archive", """{"scope":"skills"}""")
                    )
                )
            ),
            ChatTurnDto(role = "tool", content = "hasil search", tool_call_id = "call_1"),
            ChatTurnDto(role = "assistant", content = "jawaban 1"),
            ChatTurnDto(role = "user", content = "pesan 2")
        )

        val trimmed = ChatSseClient.trimConversationWindow(turns, maxTurns = 3)
        assertEquals(2, trimmed.size)
        assertEquals("assistant", trimmed[0].role)
        assertEquals("jawaban 1", trimmed[0].content)
        assertEquals("user", trimmed[1].role)
    }

    @Test
    fun extractStreamChunkHandlesSseErrorsArrayContentAndReasoningLength() {
        val client = ChatSseClient()

        val errChunk = client.extractStreamChunk("""{"error":{"message":"Context limit exceeded"}}""")
        assertNotNull(errChunk)
        assertEquals("Context limit exceeded", errChunk?.streamError)

        val arrayChunk = client.extractStreamChunk(
            """{"choices":[{"delta":{"content":[{"type":"text","text":"Halo "},{"type":"text","text":"Tuan"}]},"finish_reason":null}]}"""
        )
        assertEquals("Halo Tuan", arrayChunk?.textDelta)

        val reasoningLengthChunk = client.extractStreamChunk(
            """{"choices":[{"delta":{"reasoning_content":"sedang berpikir..."},"finish_reason":"length"}]}"""
        )
        assertNotNull(reasoningLengthChunk)
        assertTrue(reasoningLengthChunk?.sawReasoning == true)
        assertEquals("length", reasoningLengthChunk?.finishReason)
    }

    @Test
    fun directLlmAndVisionPayloadHandleArrayContentAndNullAssistantToolContent() {
        val raw = """{"choices":[{"message":{"content":[{"type":"text","text":"Hasil akhir."}]},"finish_reason":"length"}]}"""
        assertEquals("Hasil akhir.", DirectLlmClient.extractCompletionContent(raw))
        val truncatedPayload = DirectLlmClient.extractCompletionPayload(raw)
        assertEquals("Hasil akhir.", truncatedPayload.content)
        assertEquals("length", truncatedPayload.finishReason)
        assertTrue(truncatedPayload.isTruncated)

        val stoppedPayload = DirectLlmClient.extractCompletionPayload(
            """{"choices":[{"message":{"content":"Selesai"},"finish_reason":"stop"}]}"""
        )
        assertEquals("stop", stoppedPayload.finishReason)
        org.junit.Assert.assertFalse(stoppedPayload.isTruncated)

        val payload = VisionPayloadHelper.buildChatRequestJson(
            model = "gpt-4o-mini",
            messages = listOf(
                ChatTurnDto(
                    role = "assistant",
                    content = "",
                    tool_calls = listOf(
                        LlmToolCallDto(
                            id = "call_skill",
                            function = LlmToolCallFunctionDto("manage_skill", "{}")
                        )
                    )
                )
            ),
            json = json
        )
        val msgObj = json.parseToJsonElement(payload).jsonObject["messages"]!!.jsonArray[0].jsonObject
        assertEquals(JsonNull, msgObj["content"])
    }

    @Test
    fun normalizeTurnsForLlmDropsLeadingAssistantAndMergesConsecutiveUserTurns() {
        val rawTurns = listOf(
            ChatTurnDto(role = "assistant", content = "Selamat datang, Tuan Wisnu."),
            ChatTurnDto(role = "user", content = "Simpan link ini"),
            ChatTurnDto(role = "user", content = "Rem jngn pake skill apapun"),
            ChatTurnDto(role = "assistant", content = "Baik Tuan."),
            ChatTurnDto(role = "user", content = "Terima kasih")
        )

        val normalized = ChatSseClient.normalizeTurnsForLlm(rawTurns)
        assertEquals(3, normalized.size)
        assertEquals("user", normalized[0].role)
        assertEquals("Simpan link ini\n\nRem jngn pake skill apapun", normalized[0].content)
        assertEquals("assistant", normalized[1].role)
        assertEquals("Baik Tuan.", normalized[1].content)
        assertEquals("user", normalized[2].role)
        assertEquals("Terima kasih", normalized[2].content)
    }

    @Test
    fun isToolsUnsupportedErrorDetectsLiteLlmToolRejectionPhrasings() {
        assertTrue(
            ChatSseClient.isToolsUnsupportedError(
                rawBody = """{"error":{"message":"litellm.BadRequestError: OpenAIException - tools is not allowed for this model"}}""",
                parsedMsg = "litellm.BadRequestError: OpenAIException - tools is not allowed for this model"
            )
        )
        assertTrue(
            ChatSseClient.isToolsUnsupportedError(
                rawBody = """{"error":{"message":"Extra inputs are not permitted: tool_choice"}}""",
                parsedMsg = "Extra inputs are not permitted: tool_choice"
            )
        )
        assertTrue(
            ChatSseClient.isToolsUnsupportedError(
                rawBody = """{"error":{"message":"litellm.BadRequestError: OpenAIException - 3 validation errors: {'type': 'missing', 'loc': 'body.0.ChatCompletionMessageFunctionToolCallParam.type', 'msg': 'Field required'}"}}""",
                parsedMsg = "litellm.BadRequestError: OpenAIException - 3 validation errors: {'type': 'missing', 'loc': 'body.0.ChatCompletionMessageFunctionToolCallParam.type', 'msg': 'Field required'}"
            )
        )
        assertTrue(
            !ChatSseClient.isToolsUnsupportedError(
                rawBody = """{"error":{"message":"litellm.BadRequestError: Context window exceeded"}}""",
                parsedMsg = "litellm.BadRequestError: Context window exceeded"
            )
        )
    }

    @Test
    fun isReasoningEffortUnsupportedErrorDetectsRejectionAndIgnoresOtherErrors() {
        assertTrue(
            ChatSseClient.isReasoningEffortUnsupportedError(
                rawBody = """{"error":{"message":"Unrecognized request argument supplied: reasoning_effort"}}""",
                parsedMsg = "Unrecognized request argument supplied: reasoning_effort"
            )
        )
        assertTrue(
            ChatSseClient.isReasoningEffortUnsupportedError(
                rawBody = """{"error":{"message":"Extra inputs are not permitted: reasoning_effort"}}""",
                parsedMsg = "Extra inputs are not permitted: reasoning_effort"
            )
        )
        assertTrue(
            ChatSseClient.isReasoningEffortUnsupportedError(
                rawBody = """{"error":{"message":"reasoning.effort is not supported for this model"}}""",
                parsedMsg = "reasoning.effort is not supported for this model"
            )
        )
        assertTrue(
            !ChatSseClient.isReasoningEffortUnsupportedError(
                rawBody = """{"error":{"message":"litellm.BadRequestError: Context window exceeded"}}""",
                parsedMsg = "litellm.BadRequestError: Context window exceeded"
            )
        )
        assertTrue(
            !ChatSseClient.isReasoningEffortUnsupportedError(
                rawBody = """{"error":{"message":"tools is not allowed for this model"}}""",
                parsedMsg = "tools is not allowed for this model"
            )
        )
    }
}


