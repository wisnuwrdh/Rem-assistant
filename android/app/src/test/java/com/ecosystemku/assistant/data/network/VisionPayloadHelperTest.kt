package com.ecosystemku.assistant.data.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionPayloadHelperTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun textOnlyMessagesRemainPlainStringContent() {
        val raw = VisionPayloadHelper.buildChatRequestJson(
            model = "deepseek/deepseek-chat",
            messages = listOf(
                ChatTurnDto(role = "system", content = "Kamu adalah Rem."),
                ChatTurnDto(role = "user", content = "Halo Rem!")
            ),
            json = json
        )
        val root = json.parseToJsonElement(raw).jsonObject
        val msgs = root["messages"]!!.jsonArray
        assertEquals(2, msgs.size)
        val userContent = msgs[1].jsonObject["content"]
        assertTrue(userContent is JsonPrimitive && userContent.isString)
        assertEquals("Halo Rem!", userContent!!.jsonPrimitive.content)
    }

    @Test
    fun visionMessagesSerializeAsOpenAiContentArray() {
        val raw = VisionPayloadHelper.buildChatRequestJson(
            model = "google/gemini-2.0-flash-001",
            messages = listOf(
                ChatTurnDto(role = "system", content = "System"),
                ChatTurnDto(
                    role = "user",
                    content = "Catat struk ini",
                    imageDataUrls = listOf("data:image/jpeg;base64,AAA", "data:image/jpeg;base64,BBB")
                )
            ),
            json = json
        )
        val root = json.parseToJsonElement(raw).jsonObject
        val msgs = root["messages"]!!.jsonArray
        val contentArr = msgs[1].jsonObject["content"]
        assertTrue(contentArr is JsonArray)
        val parts = contentArr!!.jsonArray
        assertEquals(3, parts.size)
        assertEquals("text", parts[0].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("Catat struk ini", parts[0].jsonObject["text"]!!.jsonPrimitive.content)
        assertEquals("image_url", parts[1].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals(
            "data:image/jpeg;base64,AAA",
            parts[1].jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content
        )
        assertEquals(
            "auto",
            parts[1].jsonObject["image_url"]!!.jsonObject["detail"]!!.jsonPrimitive.content
        )
    }

    @Test
    fun blankTextWithImagesUsesFallbackPromptText() {
        val raw = VisionPayloadHelper.buildChatRequestJson(
            model = "gpt-4o-mini",
            messages = listOf(
                ChatTurnDto(
                    role = "user",
                    content = "",
                    imageDataUrls = listOf("data:image/jpeg;base64,XYZ")
                )
            ),
            json = json
        )
        val root = json.parseToJsonElement(raw).jsonObject
        val parts = root["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonArray
        assertEquals("Lihat gambar ini.", parts[0].jsonObject["text"]!!.jsonPrimitive.content)
    }

    @Test
    fun detectsNonVisionModelErrors() {
        assertTrue(
            VisionPayloadHelper.isVisionUnsupportedError(
                rawBody = """{"error":{"message":"No endpoints found that support image input (image_url)"}}""",
                parsedMsg = null
            )
        )
        assertTrue(
            VisionPayloadHelper.isVisionUnsupportedError(
                rawBody = "",
                parsedMsg = "Invalid type for 'messages[1].content': content must be a string."
            )
        )
        assertTrue(
            VisionPayloadHelper.isVisionUnsupportedError(
                rawBody = "Model does not support multimodal vision inputs",
                parsedMsg = null
            )
        )
        assertFalse(
            VisionPayloadHelper.isVisionUnsupportedError(
                rawBody = """{"error":{"message":"Rate limit exceeded"}}""",
                parsedMsg = "Rate limit exceeded"
            )
        )
    }

    @Test
    fun toolsAndToolCallsAlwaysIncludeTypeFunctionEvenWithDefaultJson() {
        val raw = VisionPayloadHelper.buildChatRequestJson(
            model = "gpt-4o-mini",
            messages = listOf(
                ChatTurnDto(role = "user", content = "catat pemasukan 133000"),
                ChatTurnDto(
                    role = "assistant",
                    content = "",
                    tool_calls = listOf(
                        LlmToolCallDto(
                            id = "",
                            type = "function",
                            function = LlmToolCallFunctionDto(name = "manage_cucimoney", arguments = "")
                        )
                    )
                ),
                ChatTurnDto(role = "tool", content = "Berhasil", tool_call_id = "call_manage_cucimoney_0")
            ),
            tools = RemToolDefinitions.ALL_TOOLS.take(2),
            toolChoice = "auto",
            json = Json { ignoreUnknownKeys = true }
        )

        val root = json.parseToJsonElement(raw).jsonObject
        val toolsArr = root["tools"]!!.jsonArray
        assertEquals(2, toolsArr.size)
        assertEquals("function", toolsArr[0].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("function", toolsArr[1].jsonObject["type"]!!.jsonPrimitive.content)

        val assistantMsg = root["messages"]!!.jsonArray[1].jsonObject
        val tcObj = assistantMsg["tool_calls"]!!.jsonArray[0].jsonObject
        assertEquals("function", tcObj["type"]!!.jsonPrimitive.content)
        assertTrue(tcObj["id"]!!.jsonPrimitive.content.isNotBlank())
        val fnObj = tcObj["function"]!!.jsonObject
        assertEquals("manage_cucimoney", fnObj["name"]!!.jsonPrimitive.content)
        assertEquals("{}", fnObj["arguments"]!!.jsonPrimitive.content)
    }

    @Test
    fun reasoningEffortOmittedWhenNullOrBlankAndSerializedWhenProvided() {
        val defaultRaw = VisionPayloadHelper.buildChatRequestJson(
            model = "gpt-4o-mini",
            messages = listOf(ChatTurnDto(role = "user", content = "Halo")),
            json = json
        )
        assertFalse(json.parseToJsonElement(defaultRaw).jsonObject.containsKey("reasoning_effort"))

        val blankRaw = VisionPayloadHelper.buildChatRequestJson(
            model = "gpt-4o-mini",
            messages = listOf(ChatTurnDto(role = "user", content = "Halo")),
            reasoningEffort = "   ",
            json = json
        )
        assertFalse(json.parseToJsonElement(blankRaw).jsonObject.containsKey("reasoning_effort"))

        val highRaw = VisionPayloadHelper.buildChatRequestJson(
            model = "o3-mini",
            messages = listOf(ChatTurnDto(role = "user", content = "Analisis ini")),
            reasoningEffort = " high ",
            json = json
        )
        val highRoot = json.parseToJsonElement(highRaw).jsonObject
        assertEquals("high", highRoot["reasoning_effort"]!!.jsonPrimitive.content)
    }

    @Test
    fun reasoningEffortPresetParsingAndAutoTokenFloorWorkAsExpected() {
        assertEquals(ReasoningEffortPreset.AUTO, ReasoningEffortPreset.fromKey(null))
        assertEquals(ReasoningEffortPreset.AUTO, ReasoningEffortPreset.fromKey("unknown"))
        assertEquals(ReasoningEffortPreset.LOW, ReasoningEffortPreset.fromKey("low"))
        assertEquals(ReasoningEffortPreset.MEDIUM, ReasoningEffortPreset.fromKey("MEDIUM"))
        assertEquals(ReasoningEffortPreset.HIGH, ReasoningEffortPreset.fromKey(" high "))

        assertEquals(1000, ReasoningEffortPreset.AUTO.effectiveMaxTokens(1000))
        assertEquals(1000, ReasoningEffortPreset.LOW.effectiveMaxTokens(1000))
        assertEquals(1800, ReasoningEffortPreset.MEDIUM.effectiveMaxTokens(1000))
        assertEquals(3000, ReasoningEffortPreset.MEDIUM.effectiveMaxTokens(3000))
        assertEquals(3000, ReasoningEffortPreset.HIGH.effectiveMaxTokens(1000))
        assertEquals(3000, ReasoningEffortPreset.HIGH.effectiveMaxTokens(1800))
        assertEquals(4096, ReasoningEffortPreset.HIGH.effectiveMaxTokens(4096))
    }
}

