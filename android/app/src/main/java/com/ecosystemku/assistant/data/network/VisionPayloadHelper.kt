package com.ecosystemku.assistant.data.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put

object VisionPayloadHelper {

    private val toolJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun buildChatRequestJson(
        model: String,
        messages: List<ChatTurnDto>,
        temperature: Double = 0.75,
        maxTokens: Int = 1800,
        stream: Boolean = true,
        tools: List<LlmToolDefinitionDto>? = null,
        toolChoice: String? = null,
        reasoningEffort: String? = null,
        json: Json = toolJson
    ): String {
        val hasTools = !tools.isNullOrEmpty()
        val root: JsonObject = buildJsonObject {
            put("model", model)
            put(
                "messages",
                buildJsonArray {
                    messages.forEach { turn ->
                        add(
                            buildJsonObject {
                                put("role", turn.role)
                                if (turn.imageDataUrls.isNotEmpty()) {
                                    put(
                                        "content",
                                        buildJsonArray {
                                            val textPart = turn.content.ifBlank { "Lihat gambar ini." }
                                            add(
                                                buildJsonObject {
                                                    put("type", "text")
                                                    put("text", textPart)
                                                }
                                            )
                                            turn.imageDataUrls.forEach { url ->
                                                add(
                                                    buildJsonObject {
                                                        put("type", "image_url")
                                                        put(
                                                            "image_url",
                                                            buildJsonObject {
                                                                put("url", url)
                                                                put("detail", "auto")
                                                            }
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    )
                                } else if (turn.role == "assistant" && !turn.tool_calls.isNullOrEmpty() && turn.content.isBlank()) {
                                    put("content", kotlinx.serialization.json.JsonNull)
                                } else {
                                    put("content", JsonPrimitive(turn.content))
                                }
                                if (!turn.tool_calls.isNullOrEmpty()) {
                                    val normalizedCalls = turn.tool_calls.mapIndexed { idx, tc ->
                                        val fnName = tc.function.name.trim()
                                        LlmToolCallDto(
                                            id = tc.id.ifBlank { "call_${fnName.ifBlank { "fn" }}_$idx" },
                                            type = tc.type.ifBlank { "function" },
                                            function = LlmToolCallFunctionDto(
                                                name = fnName,
                                                arguments = tc.function.arguments.ifBlank { "{}" }
                                            )
                                        )
                                    }
                                    put("tool_calls", toolJson.encodeToJsonElement(normalizedCalls))
                                }
                                if (!turn.tool_call_id.isNullOrBlank()) {
                                    put("tool_call_id", turn.tool_call_id)
                                }
                            }
                        )
                    }
                }
            )
            put("temperature", temperature)
            put("max_tokens", maxTokens)
            put("stream", stream)
            val trimmedReasoning = reasoningEffort?.trim().orEmpty()
            if (trimmedReasoning.isNotEmpty()) {
                put("reasoning_effort", trimmedReasoning)
            }
            if (hasTools && tools != null) {
                put("tools", toolJson.encodeToJsonElement(tools))
                put("tool_choice", toolChoice ?: "auto")
            }
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    fun isVisionUnsupportedError(rawBody: String, parsedMsg: String?): Boolean {
        val hay = "$rawBody ${parsedMsg.orEmpty()}".lowercase()
        val directKeywords = listOf(
            "image_url",
            "vision",
            "multimodal",
            "content must be a string",
            "does not support image",
            "not support image",
            "images are not supported",
            "unsupported image",
            "cannot read image"
        )
        if (directKeywords.any { hay.contains(it) }) return true
        val mentionsImage = hay.contains("image") && (
            hay.contains("unsupported") ||
                hay.contains("not support") ||
                hay.contains("invalid")
            )
        return mentionsImage
    }
}
