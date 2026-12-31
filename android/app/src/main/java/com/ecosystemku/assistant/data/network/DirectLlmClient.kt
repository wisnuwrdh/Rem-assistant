package com.ecosystemku.assistant.data.network

import com.ecosystemku.assistant.data.local.AiConfigField
import com.ecosystemku.assistant.data.local.ApiKeyStore
import com.ecosystemku.assistant.data.local.LlmProfileConfigStoreLogic
import com.ecosystemku.assistant.data.local.LlmProfileSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume

data class LlmConfig(
    val url: String,
    val model: String,
    val key: String
)

data class CompletionPayload(
    val content: String,
    val finishReason: String? = null
) {
    val isTruncated: Boolean
        get() = finishReason.equals("length", ignoreCase = true)
}

object DirectLlmClient {
    const val LLM_MISSING_MESSAGE =
        "LLM belum dikonfigurasi. Isi Base URL, API Key, dan Model di Setelan."

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun resolveProfileConfig(slot: LlmProfileSlot): LlmConfig? {
        val base = ApiKeyStore.getValue(LlmProfileConfigStoreLogic.baseUrlField(slot)).trim()
        val model = ApiKeyStore.getValue(LlmProfileConfigStoreLogic.modelField(slot)).trim()
        val key = ApiKeyStore.getValue(LlmProfileConfigStoreLogic.apiKeyField(slot)).trim()
        return buildConfig(base = base, model = model, key = key)
    }

    fun resolveConfig(): LlmConfig? = resolveProfileConfig(LlmProfileSlot.PRIMARY)

    fun resolveChatConfig(): LlmConfig? {
        val activeSlot = ApiKeyStore.getActiveChatProfile()
        return resolveProfileConfig(activeSlot) ?: resolveProfileConfig(LlmProfileSlot.PRIMARY)
    }

    fun resolveVisionConfig(useActiveChatProfile: Boolean = false): LlmConfig? {
        val visionBase = ApiKeyStore.getValue(AiConfigField.LLM_VISION_BASE_URL).trim()
        val visionModel = ApiKeyStore.getValue(AiConfigField.LLM_VISION_MODEL).trim()
        val visionKey = ApiKeyStore.getValue(AiConfigField.LLM_VISION_API_KEY).trim()
        val hasCustomVision = visionBase.isNotEmpty() || visionModel.isNotEmpty() || visionKey.isNotEmpty()
        val fallbackSlot = if (useActiveChatProfile && !hasCustomVision) {
            ApiKeyStore.getActiveChatProfile()
        } else {
            LlmProfileSlot.PRIMARY
        }
        val fallbackBase = ApiKeyStore.getValue(LlmProfileConfigStoreLogic.baseUrlField(fallbackSlot)).trim()
            .ifEmpty { ApiKeyStore.getValue(AiConfigField.LLM_BASE_URL).trim() }
        val fallbackModel = ApiKeyStore.getValue(LlmProfileConfigStoreLogic.modelField(fallbackSlot)).trim()
            .ifEmpty { ApiKeyStore.getValue(AiConfigField.LLM_MODEL).trim() }
        val fallbackKey = ApiKeyStore.getValue(LlmProfileConfigStoreLogic.apiKeyField(fallbackSlot)).trim()
            .ifEmpty { ApiKeyStore.getValue(AiConfigField.LLM_API_KEY).trim() }
        return buildConfig(
            base = visionBase.ifEmpty { fallbackBase },
            model = visionModel.ifEmpty { fallbackModel },
            key = visionKey.ifEmpty { fallbackKey }
        )
    }

    fun resolveActiveConfig(
        forVision: Boolean,
        useActiveChatProfile: Boolean = false
    ): LlmConfig? = when {
        forVision -> resolveVisionConfig(useActiveChatProfile = useActiveChatProfile)
        useActiveChatProfile -> resolveChatConfig()
        else -> resolveConfig()
    }

    private fun buildConfig(base: String, model: String, key: String): LlmConfig? {
        if (base.isEmpty() || model.isEmpty() || key.isEmpty()) return null
        if (!base.startsWith("http://", ignoreCase = true) &&
            !base.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }

        val trimmed = base.trimEnd('/')
        val url = if (trimmed.endsWith("/chat/completions", ignoreCase = true)) {
            trimmed
        } else {
            "$trimmed/chat/completions"
        }
        return LlmConfig(url = url, model = model, key = key)
    }

    suspend fun complete(
        httpClient: OkHttpClient,
        messages: List<ChatTurnDto>,
        temperature: Double = 0.6,
        maxTokens: Int = 700,
        forVision: Boolean = false,
        reasoningEffort: String? = null,
        useActiveChatProfile: Boolean = false
    ): Result<String> = completeWithMeta(
        httpClient = httpClient,
        messages = messages,
        temperature = temperature,
        maxTokens = maxTokens,
        forVision = forVision,
        reasoningEffort = reasoningEffort,
        useActiveChatProfile = useActiveChatProfile
    ).map { it.content }

    suspend fun completeWithMeta(
        httpClient: OkHttpClient,
        messages: List<ChatTurnDto>,
        temperature: Double = 0.6,
        maxTokens: Int = 700,
        forVision: Boolean = false,
        reasoningEffort: String? = null,
        useActiveChatProfile: Boolean = false
    ): Result<CompletionPayload> {
        val first = executeCompletionCall(
            httpClient = httpClient,
            messages = messages,
            temperature = temperature,
            maxTokens = maxTokens,
            forVision = forVision,
            reasoningEffort = reasoningEffort,
            useActiveChatProfile = useActiveChatProfile
        )
        if (first.isSuccess || reasoningEffort.isNullOrBlank()) return first
        val err = first.exceptionOrNull()
        if (err is ReasoningUnsupportedException) {
            return executeCompletionCall(
                httpClient = httpClient,
                messages = messages,
                temperature = temperature,
                maxTokens = maxTokens,
                forVision = forVision,
                reasoningEffort = null,
                useActiveChatProfile = useActiveChatProfile
            )
        }
        return first
    }

    private class ReasoningUnsupportedException(message: String) : IllegalStateException(message)

    private suspend fun executeCompletionCall(
        httpClient: OkHttpClient,
        messages: List<ChatTurnDto>,
        temperature: Double,
        maxTokens: Int,
        forVision: Boolean,
        reasoningEffort: String?,
        useActiveChatProfile: Boolean
    ): Result<CompletionPayload> = withContext(Dispatchers.IO) {
        val config = resolveActiveConfig(
            forVision = forVision,
            useActiveChatProfile = useActiveChatProfile
        ) ?: return@withContext Result.failure(
            IllegalStateException(LLM_MISSING_MESSAGE)
        )

        val req = runCatching {
            val payload = VisionPayloadHelper.buildChatRequestJson(
                model = config.model,
                messages = messages,
                temperature = temperature,
                maxTokens = maxTokens,
                stream = false,
                reasoningEffort = reasoningEffort,
                json = json
            )
            Request.Builder()
                .url(config.url)
                .header("Authorization", "Bearer ${config.key}")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
        }.getOrElse { err ->
            return@withContext Result.failure(err)
        }

        val call = httpClient.newCall(req)
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            if (!resp.isSuccessful) {
                                if (resp.code == 429) {
                                    error("quota")
                                }
                                val upstreamMsg = extractErrorMessage(raw)
                                if (!reasoningEffort.isNullOrBlank() &&
                                    (resp.code == 400 || resp.code == 422) &&
                                    ChatSseClient.isReasoningEffortUnsupportedError(raw, upstreamMsg)
                                ) {
                                    throw ReasoningUnsupportedException(
                                        upstreamMsg ?: "reasoning_effort unsupported (${resp.code})"
                                    )
                                }
                                val msg = when {
                                    resp.code == 401 || resp.code == 403 ->
                                        upstreamMsg ?: "API Key LLM ditolak (${resp.code})"
                                    resp.code == 404 ->
                                        upstreamMsg ?: "Base URL / Model tidak ditemukan (404)"
                                    forVision && VisionPayloadHelper.isVisionUnsupportedError(raw, upstreamMsg) ->
                                        "Model AI aktif tidak mendukung input gambar (vision). Atur Model Vision di Setelan atau isi deskripsi manual."
                                    else -> upstreamMsg ?: "AI provider error (${resp.code})"
                                }
                                error(msg)
                            }

                            val payload = extractCompletionPayload(raw)
                            if (payload.content.isBlank()) {
                                error(extractEmptyCompletionHint(raw))
                            }
                            payload
                        }
                    }
                    if (cont.isActive) cont.resume(result)
                }
            })
        }
    }

    internal fun extractEmptyCompletionHint(rawJson: String): String {
        if (rawJson.isBlank()) return "Respons AI kosong"
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val choices = root["choices"] as? JsonArray ?: return@runCatching "Respons AI kosong"
            val first = choices.firstOrNull() as? JsonObject ?: return@runCatching "Respons AI kosong"
            val finishReason = (first["finish_reason"] as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.content
                ?.trim()
                ?.lowercase()
                .orEmpty()
            val message = first["message"] as? JsonObject
            val refusal = extractContentText(message?.get("refusal"))?.trim().orEmpty()
            val hasReasoning = !extractContentText(message?.get("reasoning_content")).isNullOrBlank() ||
                !extractContentText(message?.get("reasoning")).isNullOrBlank()

            when {
                refusal.isNotEmpty() -> "AI menolak permintaan: ${refusal.take(120)}"
                finishReason == "content_filter" -> "Respons AI kosong (diblokir filter keamanan model)"
                finishReason == "length" && hasReasoning -> "Respons AI kosong (batas token habis saat berpikir/reasoning)"
                finishReason == "length" -> "Respons AI kosong (terpotong batas max_tokens)"
                hasReasoning -> "Respons AI kosong (model hanya mengirim reasoning tanpa jawaban akhir)"
                finishReason.isNotEmpty() && finishReason != "stop" -> "Respons AI kosong ($finishReason)"
                else -> "Respons AI kosong"
            }
        }.getOrDefault("Respons AI kosong")
    }

    fun extractContentText(element: JsonElement?): String? {
        return when (element) {
            is JsonPrimitive -> element.takeIf { it.isString }?.content
            is JsonArray -> {
                val joined = element.mapNotNull { item ->
                    when (item) {
                        is JsonPrimitive -> item.takeIf { it.isString }?.content
                        is JsonObject -> {
                            val type = (item["type"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
                            if (type.isBlank() || type == "text" || type == "output_text") {
                                (item["text"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                                    ?: (item["content"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                            } else null
                        }
                        else -> null
                    }
                }.joinToString("")
                joined.takeIf { it.isNotEmpty() }
            }
            else -> null
        }
    }

    internal fun extractCompletionPayload(rawJson: String): CompletionPayload {
        if (rawJson.isBlank()) return CompletionPayload(content = "")
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val choices = root["choices"] as? JsonArray ?: return@runCatching CompletionPayload(content = "")
            val first = choices.firstOrNull() as? JsonObject ?: return@runCatching CompletionPayload(content = "")
            val message = first["message"] as? JsonObject
            val msgText = extractContentText(message?.get("content"))
                ?: (first["text"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val finishReason = (first["finish_reason"] as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.content
                ?.trim()
                ?.lowercase()
                ?.takeIf { it.isNotEmpty() }
            CompletionPayload(
                content = msgText?.trim().orEmpty(),
                finishReason = finishReason
            )
        }.getOrDefault(CompletionPayload(content = ""))
    }

    fun extractCompletionContent(rawJson: String): String =
        extractCompletionPayload(rawJson).content

    fun extractErrorMessage(rawBody: String): String? {
        if (rawBody.isBlank()) return null
        return runCatching {
            val root = json.parseToJsonElement(rawBody).jsonObject
            val errObj = root["error"]
            when (errObj) {
                is JsonObject -> (errObj["message"] as? JsonPrimitive)
                    ?.takeIf { it.isString }
                    ?.content
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                is JsonPrimitive -> errObj.takeIf { it.isString }
                    ?.content
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                else -> (root["message"] as? JsonPrimitive)
                    ?.takeIf { it.isString }
                    ?.content
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
    }

    fun stripJsonObjectFences(raw: String): String {
        val clean = unwrapThinkAndCodeFence(raw)
        extractValidJsonSlice(clean, onlyObjects = true)?.let { return it }
        val firstBrace = clean.indexOf('{')
        if (firstBrace != -1) {
            val lastBrace = clean.lastIndexOf('}')
            if (lastBrace > firstBrace) {
                return clean.slice(firstBrace..lastBrace)
            }
        }
        return clean
    }

    fun stripJsonFences(raw: String): String {
        val clean = unwrapThinkAndCodeFence(raw)
        extractValidJsonSlice(clean, onlyObjects = false)?.let { return it }
        val firstBracket = clean.indexOf('[')
        val firstBrace = clean.indexOf('{')
        if (firstBracket != -1 && (firstBrace == -1 || firstBracket < firstBrace)) {
            val lastBracket = clean.lastIndexOf(']')
            if (lastBracket > firstBracket) {
                val candidate = clean.slice(firstBracket..lastBracket)
                if (parseStrictJsonOrNull(candidate, json) != null) {
                    return candidate
                }
            }
        }
        if (firstBrace != -1) {
            val lastBrace = clean.lastIndexOf('}')
            if (lastBrace > firstBrace) return clean.slice(firstBrace..lastBrace)
        }
        return clean
    }

    internal fun extractFirstValidJsonElement(raw: String, parser: Json = json): JsonElement? {
        if (raw.isBlank()) return null
        val stripped = stripJsonFences(raw)
        parseStrictJsonOrNull(stripped, parser)?.let { return it }
        val slice = extractValidJsonSlice(raw, onlyObjects = false, parser = parser) ?: return null
        return parseStrictJsonOrNull(slice, parser)
    }

    private fun extractValidJsonSlice(
        text: String,
        onlyObjects: Boolean,
        parser: Json = json
    ): String? {
        val targets = if (onlyObjects) charArrayOf('{') else charArrayOf('[', '{')
        var searchFrom = 0
        while (searchFrom < text.length) {
            val startIdx = text.indexOfAny(targets, startIndex = searchFrom)
            if (startIdx == -1) break
            val slice = extractBalancedJsonSlice(text, startIdx)
            if (slice != null && parseStrictJsonOrNull(slice, parser) != null) {
                return slice
            }
            searchFrom = startIdx + 1
        }
        return null
    }

    private fun parseStrictJsonOrNull(text: String, parser: Json): JsonElement? =
        runCatching { parser.parseToJsonElement(text) }
            .getOrNull()
            ?.takeIf { isStrictJsonElement(it) }

    private fun isStrictJsonElement(element: JsonElement): Boolean = when (element) {
        is JsonNull -> true
        is JsonPrimitive -> {
            if (element.isString) {
                true
            } else {
                val raw = element.content
                raw == "true" || raw == "false" || raw == "null" || STRICT_JSON_NUMBER_REGEX.matches(raw)
            }
        }
        is JsonArray -> element.all { isStrictJsonElement(it) }
        is JsonObject -> element.values.all { isStrictJsonElement(it) }
    }

    private val STRICT_JSON_NUMBER_REGEX =
        Regex("""-?(?:0|[1-9]\d*)(?:\.\d+)?(?:[eE][+-]?\d+)?""")

    internal fun extractBalancedJsonSlice(raw: String, startIdx: Int): String? {
        val openChar = raw[startIdx]
        val closeChar = if (openChar == '[') ']' else '}'
        var depth = 0
        var inString = false
        var escaped = false
        for (i in startIdx until raw.length) {
            val c = raw[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\' && inString) {
                escaped = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (inString) continue
            if (c == openChar) depth++
            if (c == closeChar) {
                depth--
                if (depth == 0) {
                    return raw.substring(startIdx, i + 1)
                }
            }
        }
        return null
    }

    internal fun unwrapThinkAndCodeFence(raw: String): String {
        val withoutClosedThink = raw
            .replace(Regex("""<think>[\s\S]*?</think>""", RegexOption.IGNORE_CASE), "")
        val noThink = withoutClosedThink
            .replace(Regex("""^[\s\S]*?</think>""", RegexOption.IGNORE_CASE), "")
            .trim()
        val fenceMatch = Regex("""```(?:json)?\s*([\s\S]*?)```""", RegexOption.IGNORE_CASE).find(noThink)
        if (fenceMatch != null) {
            return fenceMatch.groupValues[1].trim()
        }
        return noThink
            .replace(Regex("""```json\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""```\s*"""), "")
            .trim()
    }
}
