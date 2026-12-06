package com.ecosystemku.assistant.data.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put

object VisionPayloadHelper {

    fun buildChatRequestJson(
        model: String,
        messages: List<ChatTurnDto>,
        temperature: Double = 0.75,
        maxTokens: Int = 1800,
        stream: Boolean = true,
        tools: List<LlmToolDefinitionDto>? = null,
        toolChoice: String? = null,
        json: Json = Json { ignoreUnknownKeys = true }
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
                                    put("tool_calls", json.encodeToJsonElement(turn.tool_calls))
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
            if (hasTools && tools != null) {
                put("tools", json.encodeToJsonElement(tools))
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
