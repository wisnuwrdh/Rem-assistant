package com.ecosystemku.assistant.data.network

import com.ecosystemku.assistant.data.audio.TtsLanguagePreset
import com.ecosystemku.assistant.data.local.AiConfigField
import com.ecosystemku.assistant.data.local.ApiKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@Serializable
data class ChatTurnDto(
    val role: String,
    val content: String,
    val tool_calls: List<LlmToolCallDto>? = null,
    val tool_call_id: String? = null,
    @Transient
    val imageDataUrls: List<String> = emptyList(),
    @Transient
    val attachedDocumentFilenames: List<String> = emptyList(),
    @Transient
    val rawUserText: String? = null,
    @Transient
    val maxContentChars: Int? = null
)

sealed interface ChatStreamEvent {
    data object Thinking : ChatStreamEvent
    data class PreparingTool(val toolName: String = "") : ChatStreamEvent
    data class Delta(val text: String) : ChatStreamEvent
    data class Done(
        val text: String,
        val tts: String,
        val ttsLanguage: String = "",
        val toolCalls: List<LlmToolCallDto> = emptyList()
    ) : ChatStreamEvent
    data class Error(
        val message: String,
        val toolsUnsupported: Boolean = false,
        val reasoningUnsupported: Boolean = false,
        val isEmptyResponse: Boolean = false,
        val hitTokenLimit: Boolean = false,
        val contextTooLong: Boolean = false
    ) : ChatStreamEvent
}

class ChatSseClient {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    val httpClient: OkHttpClient = AppHttpClient.shared.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val rawTestClient: OkHttpClient = AppHttpClient.shared.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun testConnection(
        profile: com.ecosystemku.assistant.data.local.LlmProfileSlot =
            com.ecosystemku.assistant.data.local.LlmProfileSlot.PRIMARY
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val profileLabel = ApiKeyStore.getProfileLabel(profile)
        val llmBase = ApiKeyStore.getValue(
            com.ecosystemku.assistant.data.local.LlmProfileConfigStoreLogic.baseUrlField(profile)
        )
        val llmModel = ApiKeyStore.getValue(
            com.ecosystemku.assistant.data.local.LlmProfileConfigStoreLogic.modelField(profile)
        )
        val llmKey = ApiKeyStore.getValue(
            com.ecosystemku.assistant.data.local.LlmProfileConfigStoreLogic.apiKeyField(profile)
        )
        if (llmBase.isBlank() || llmModel.isBlank() || llmKey.isBlank()) {
            return@withContext false to "Lengkapi Base URL, Model, & API Key $profileLabel"
        }
        val config = DirectLlmClient.resolveProfileConfig(profile)
            ?: return@withContext false to "Base URL $profileLabel harus diawali http:// atau https://"

        runCatching {
            val pingJson = VisionPayloadHelper.buildChatRequestJson(
                model = config.model,
                messages = listOf(ChatTurnDto("user", "ok")),
                temperature = 0.0,
                maxTokens = 16,
                stream = false,
                json = json
            )
            val llmReq = Request.Builder()
                .url(config.url)
                .header("Authorization", "Bearer ${config.key}")
                .post(pingJson.toRequestBody(jsonMediaType))
                .build()
            rawTestClient.newCall(llmReq).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                val upstreamErr = DirectLlmClient.extractErrorMessage(rawBody)
                when {
                    resp.isSuccessful -> true to "Terhubung ($profileLabel: ${config.model})"
                    resp.code == 401 || resp.code == 403 ->
                        false to (upstreamErr ?: "API Key $profileLabel ditolak (${resp.code})")
                    resp.code == 404 ->
                        false to (upstreamErr ?: "Base URL / Model $profileLabel tidak ditemukan (404)")
                    resp.code == 429 ->
                        false to "Rate limit / kuota $profileLabel habis (429)"
                    else -> false to (upstreamErr ?: "$profileLabel HTTP ${resp.code}")
                }
            }
        }.getOrElse { err ->
            false to "$profileLabel gagal: ${err.message?.take(40) ?: "Tidak terjangkau"}"
        }
    }

    fun streamChat(
        messages: List<ChatTurnDto>,
        systemPrompt: String,
        @Suppress("unused") currentExpression: String,
        ttsLanguage: String = TtsLanguagePreset.INDONESIAN,
        maxTokens: Int = 1800,
        tools: List<LlmToolDefinitionDto>? = null,
        toolChoice: String? = null,
        reasoningEffort: String? = null,
        temperature: Double = 0.75
    ): Flow<ChatStreamEvent> = callbackFlow {
        val sanitized = normalizeTurnsForLlm(trimConversationWindow(messages, maxTurns = 16))

        if (sanitized.isEmpty()) {
            trySend(ChatStreamEvent.Error("Tidak ada pesan valid"))
            close()
            awaitClose {}
            return@callbackFlow
        }

        val hasVisionInputs = sanitized.any { it.imageDataUrls.isNotEmpty() }
        val config = DirectLlmClient.resolveActiveConfig(
            forVision = hasVisionInputs,
            useActiveChatProfile = true
        )
        if (config == null) {
            trySend(ChatStreamEvent.Error(DirectLlmClient.LLM_MISSING_MESSAGE))
            close()
            awaitClose {}
            return@callbackFlow
        }

        val ttsRule = buildTtsLanguageRule(ttsLanguage)
        val effectiveSystem = if (ttsRule.isNotEmpty()) systemPrompt + ttsRule else systemPrompt
        val fullMessages = buildList {
            add(ChatTurnDto(role = "system", content = effectiveSystem))
            addAll(sanitized)
        }

        val hasTools = !tools.isNullOrEmpty()
        val hasReasoningEffort = !reasoningEffort.isNullOrBlank()
        val bodyJson = VisionPayloadHelper.buildChatRequestJson(
            model = config.model,
            messages = fullMessages,
            temperature = temperature.coerceIn(0.0, 1.5),
            maxTokens = maxTokens.coerceIn(500, 8192),
            stream = true,
            tools = if (hasTools) tools else null,
            toolChoice = if (hasTools) (toolChoice ?: "auto") else null,
            reasoningEffort = reasoningEffort,
            json = json
        )

        val request = Request.Builder()
            .url(config.url)
            .header("Authorization", "Bearer ${config.key}")
            .header("Accept", "text/event-stream")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        val rawFull = StringBuilder()
        val toolAccumulators = linkedMapOf<Int, ToolCallAccumulator>()
        val finished = AtomicBoolean(false)
        val emittedThinking = AtomicBoolean(false)
        val lastAnnouncedTool = AtomicReference<String?>(null)
        val lastFinishReason = AtomicReference<String?>(null)
        val sawReasoning = AtomicBoolean(false)

        fun collectToolCalls(): List<LlmToolCallDto> {
            return synchronized(toolAccumulators) {
                toolAccumulators.entries
                    .sortedBy { it.key }
                    .mapNotNull { (_, acc) ->
                        val fnName = acc.name.trim()
                        if (fnName.isEmpty()) null
                        else LlmToolCallDto(
                            id = acc.id.ifBlank { "call_${fnName}_${acc.index}" },
                            type = "function",
                            function = LlmToolCallFunctionDto(
                                name = fnName,
                                arguments = acc.arguments.toString().ifBlank { "{}" }
                            )
                        )
                    }
            }
        }

        fun emitDoneAndClose() {
            if (!finished.compareAndSet(false, true)) return
            val (text, tts, tagLang) = splitTextAndTtsTag(rawFull.toString())
            val calls = collectToolCalls()
            if (text.isBlank() && calls.isEmpty()) {
                val reason = lastFinishReason.get()
                val hitLen = reason.equals("length", ignoreCase = true)
                val msg = when {
                    hitLen && sawReasoning.get() ->
                        "Model kehabisan batas token saat berpikir sebelum menulis jawaban"
                    hitLen ->
                        "Respons AI terpotong karena batas max_tokens terlalu kecil"
                    !reason.isNullOrBlank() &&
                        reason.lowercase() !in setOf("stop", "tool_calls", "function_call") ->
                        "Respons AI kosong ($reason)"
                    else -> "Respons AI kosong"
                }
                trySend(
                    ChatStreamEvent.Error(
                        message = msg,
                        isEmptyResponse = true,
                        hitTokenLimit = hitLen
                    )
                )
            } else {
                trySend(
                    ChatStreamEvent.Done(
                        text = text,
                        tts = tts,
                        ttsLanguage = tagLang,
                        toolCalls = calls
                    )
                )
            }
            close()
        }

        val factory = EventSources.createFactory(httpClient)
        val listener = object : EventSourceListener() {
            override fun onEvent(
                eventSource: EventSource,
                id: String?,
                type: String?,
                data: String
            ) {
                if (finished.get()) return
                val payload = data.trim()
                if (payload.isEmpty()) return
                if (payload == "[DONE]") {
                    emitDoneAndClose()
                    eventSource.cancel()
                    return
                }

                val parsedChunk = extractStreamChunk(payload)
                if (parsedChunk != null) {
                    if (!parsedChunk.streamError.isNullOrBlank() &&
                        rawFull.isEmpty() &&
                        collectToolCalls().isEmpty()
                    ) {
                        if (finished.compareAndSet(false, true)) {
                            val errText = parsedChunk.streamError
                            val toolsRejected = hasTools && isToolsUnsupportedError(payload, errText)
                            val reasoningRejected = !toolsRejected &&
                                hasReasoningEffort &&
                                isReasoningEffortUnsupportedError(payload, errText)
                            val tooLong = !toolsRejected &&
                                !reasoningRejected &&
                                isContextLengthError(payload, errText)
                            trySend(
                                ChatStreamEvent.Error(
                                    message = errText,
                                    toolsUnsupported = toolsRejected,
                                    reasoningUnsupported = reasoningRejected,
                                    contextTooLong = tooLong
                                )
                            )
                            close()
                            eventSource.cancel()
                        }
                        return
                    }
                    if (!parsedChunk.finishReason.isNullOrBlank()) {
                        lastFinishReason.set(parsedChunk.finishReason)
                    }
                    if (parsedChunk.sawReasoning) {
                        sawReasoning.set(true)
                        if (rawFull.isEmpty() && emittedThinking.compareAndSet(false, true)) {
                            trySend(ChatStreamEvent.Thinking)
                        }
                    }
                    if (!parsedChunk.textDelta.isNullOrEmpty()) {
                        rawFull.append(parsedChunk.textDelta)
                        trySend(ChatStreamEvent.Delta(parsedChunk.textDelta))
                    }
                    if (parsedChunk.toolCallDeltas.isNotEmpty()) {
                        var announcedName: String? = null
                        synchronized(toolAccumulators) {
                            parsedChunk.toolCallDeltas.forEach { d ->
                                val acc = toolAccumulators.getOrPut(d.index) { ToolCallAccumulator(d.index) }
                                if (!d.id.isNullOrBlank()) acc.id = d.id
                                if (!d.nameChunk.isNullOrEmpty()) acc.name += d.nameChunk
                                if (!d.argsChunk.isNullOrEmpty()) acc.arguments.append(d.argsChunk)
                                val trimmedName = acc.name.trim()
                                if (trimmedName.isNotEmpty() && trimmedName != lastAnnouncedTool.get()) {
                                    lastAnnouncedTool.set(trimmedName)
                                    announcedName = trimmedName
                                }
                            }
                        }
                        if (rawFull.isEmpty() && announcedName != null) {
                            trySend(ChatStreamEvent.PreparingTool(announcedName!!))
                        }
                    }
                }
            }

            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                if (finished.get()) return
                val rawBody = runCatching { response?.body?.string() }.getOrNull().orEmpty()

                // Fallback jika provider mengabaikan stream=true dan mengembalikan JSON 200 OK
                if (response?.isSuccessful == true && rawBody.isNotBlank()) {
                    val fallbackText = DirectLlmClient.extractCompletionContent(rawBody)
                    val fallbackCalls = extractNonStreamToolCalls(rawBody)
                    if (fallbackText.isNotBlank() || fallbackCalls.isNotEmpty()) {
                        if (fallbackText.isNotBlank()) rawFull.append(fallbackText)
                        synchronized(toolAccumulators) {
                            fallbackCalls.forEachIndexed { idx, tc ->
                                toolAccumulators[idx] = ToolCallAccumulator(
                                    index = idx,
                                    id = tc.id,
                                    name = tc.function.name,
                                    arguments = StringBuilder(tc.function.arguments)
                                )
                            }
                        }
                        emitDoneAndClose()
                        return
                    }
                }

                if (!finished.compareAndSet(false, true)) return
                val upstreamErr = DirectLlmClient.extractErrorMessage(rawBody)
                val code = response?.code ?: -1
                val toolsRejected = hasTools && (code == 400 || code == 422) && isToolsUnsupportedError(rawBody, upstreamErr)
                val reasoningRejected = !toolsRejected &&
                    hasReasoningEffort &&
                    (code == 400 || code == 422) &&
                    isReasoningEffortUnsupportedError(rawBody, upstreamErr)
                val visionRejected = !toolsRejected &&
                    !reasoningRejected &&
                    hasVisionInputs &&
                    (code == 400 || code == 422) &&
                    VisionPayloadHelper.isVisionUnsupportedError(rawBody, upstreamErr)
                val tooLong = !toolsRejected && !reasoningRejected && !visionRejected &&
                    (code == 400 || code == 413 || code == 422) &&
                    isContextLengthError(rawBody, upstreamErr)
                val message = when {
                    visionRejected ->
                        "Model aktif (${config.model}) belum mendukung input gambar/vision. Pilih model vision atau isi Model Vision khusus di Setelan."
                    code == 429 -> "Rate limit LLM provider, coba lagi sebentar (429)"
                    code == 401 || code == 403 ->
                        upstreamErr ?: "API Key LLM ditolak ($code)"
                    code == 404 ->
                        upstreamErr ?: "Base URL / Model LLM tidak ditemukan (404)"
                    upstreamErr != null -> upstreamErr
                    response != null -> "AI provider error (HTTP $code)"
                    else -> t?.message ?: "Gagal menghubungi LLM provider"
                }
                trySend(
                    ChatStreamEvent.Error(
                        message = message,
                        toolsUnsupported = toolsRejected,
                        reasoningUnsupported = reasoningRejected,
                        contextTooLong = tooLong
                    )
                )
                close()
            }

            override fun onClosed(eventSource: EventSource) {
                if (!finished.get()) {
                    if (rawFull.isNotBlank() || collectToolCalls().isNotEmpty()) {
                        emitDoneAndClose()
                    } else if (finished.compareAndSet(false, true)) {
                        trySend(
                            ChatStreamEvent.Error(
                                message = "Koneksi stream ditutup sebelum menerima respons",
                                isEmptyResponse = true
                            )
                        )
                        close()
                    }
                }
            }
        }

        val eventSource = factory.newEventSource(request, listener)
        awaitClose {
            finished.set(true)
            eventSource.cancel()
        }
    }

    private data class ToolCallAccumulator(
        val index: Int,
        var id: String = "",
        var name: String = "",
        val arguments: StringBuilder = StringBuilder()
    )

    internal data class ToolCallDelta(
        val index: Int,
        val id: String?,
        val nameChunk: String?,
        val argsChunk: String?
    )

    internal data class StreamChunk(
        val textDelta: String?,
        val toolCallDeltas: List<ToolCallDelta>,
        val finishReason: String? = null,
        val sawReasoning: Boolean = false,
        val streamError: String? = null
    )

    internal fun extractStreamChunk(payloadJson: String): StreamChunk? {
        return runCatching {
            val root = json.parseToJsonElement(payloadJson).jsonObject
            if (root["error"] != null) {
                val errMsg = DirectLlmClient.extractErrorMessage(payloadJson) ?: "AI provider error"
                return@runCatching StreamChunk(
                    textDelta = null,
                    toolCallDeltas = emptyList(),
                    streamError = errMsg
                )
            }
            val choices = root["choices"] as? JsonArray ?: return@runCatching null
            val first = choices.firstOrNull() as? JsonObject ?: return@runCatching null

            val finishReason = (first["finish_reason"] as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.content
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            val deltaObj = first["delta"] as? JsonObject
            val msgObj = first["message"] as? JsonObject

            val deltaContent = DirectLlmClient.extractContentText(deltaObj?.get("content"))
            val msgContent = DirectLlmClient.extractContentText(msgObj?.get("content"))
            val legacyText = (first["text"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val textDelta = deltaContent?.takeIf { it.isNotEmpty() }
                ?: msgContent?.takeIf { it.isNotEmpty() }
                ?: legacyText?.takeIf { it.isNotEmpty() }

            val sawReasoning = listOfNotNull(
                DirectLlmClient.extractContentText(deltaObj?.get("reasoning_content")),
                DirectLlmClient.extractContentText(deltaObj?.get("reasoning")),
                DirectLlmClient.extractContentText(deltaObj?.get("thinking")),
                DirectLlmClient.extractContentText(msgObj?.get("reasoning_content")),
                DirectLlmClient.extractContentText(msgObj?.get("reasoning"))
            ).any { it.isNotEmpty() }

            val rawToolArray = (deltaObj?.get("tool_calls") as? JsonArray)
                ?: (msgObj?.get("tool_calls") as? JsonArray)

            val toolDeltas = rawToolArray?.mapIndexedNotNull { fallbackIdx, el ->
                val obj = el as? JsonObject ?: return@mapIndexedNotNull null
                val idx = (obj["index"] as? JsonPrimitive)?.intOrNull ?: fallbackIdx
                val id = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                val fnObj = obj["function"] as? JsonObject
                val fnName = (fnObj?.get("name") as? JsonPrimitive)?.takeIf { it.isString }?.content
                val fnArgs = (fnObj?.get("arguments") as? JsonPrimitive)?.takeIf { it.isString }?.content
                ToolCallDelta(index = idx, id = id, nameChunk = fnName, argsChunk = fnArgs)
            } ?: run {
                val legacyFn = (deltaObj?.get("function_call") as? JsonObject)
                    ?: (msgObj?.get("function_call") as? JsonObject)
                if (legacyFn != null) {
                    val fnName = (legacyFn["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                    val fnArgs = (legacyFn["arguments"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                    listOf(ToolCallDelta(index = 0, id = null, nameChunk = fnName, argsChunk = fnArgs))
                } else {
                    emptyList()
                }
            }

            if (textDelta.isNullOrEmpty() && toolDeltas.isEmpty() && finishReason == null && !sawReasoning) {
                null
            } else {
                StreamChunk(
                    textDelta = textDelta,
                    toolCallDeltas = toolDeltas,
                    finishReason = finishReason,
                    sawReasoning = sawReasoning
                )
            }
        }.getOrNull()
    }

    private fun extractNonStreamToolCalls(rawJson: String): List<LlmToolCallDto> {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val choices = root["choices"] as? JsonArray ?: return@runCatching emptyList()
            val first = choices.firstOrNull() as? JsonObject ?: return@runCatching emptyList()
            val msgObj = first["message"] as? JsonObject ?: return@runCatching emptyList()
            val arr = msgObj["tool_calls"] as? JsonArray ?: return@runCatching emptyList()
            arr.mapIndexedNotNull { idx, el ->
                val obj = el as? JsonObject ?: return@mapIndexedNotNull null
                val rawId = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
                val fn = obj["function"] as? JsonObject ?: return@mapIndexedNotNull null
                val name = (fn["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
                val args = (fn["arguments"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.ifBlank { "{}" } ?: "{}"
                if (name.isBlank()) null
                else LlmToolCallDto(
                    id = rawId.ifBlank { "call_${name}_$idx" },
                    type = "function",
                    function = LlmToolCallFunctionDto(name = name, arguments = args)
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private val JA_CAPTURE_REGEX = Regex("""\[JA]([\s\S]*?)\[/JA]""", RegexOption.IGNORE_CASE)
        private val JA_STRIP_REGEX = Regex("""\[JA][\s\S]*?(\[/JA]|$)""", RegexOption.IGNORE_CASE)
        private val TTS_CAPTURE_REGEX = Regex("""\[TTS:([a-z0-9_-]+)]([\s\S]*?)\[/TTS]""", RegexOption.IGNORE_CASE)
        private val TTS_STRIP_REGEX = Regex("""\[TTS:[a-z0-9_-]+][\s\S]*?(\[/TTS]|$)""", RegexOption.IGNORE_CASE)

        private fun containsUnsupportedPhrase(hay: String): Boolean {
            return hay.contains("unsupported") ||
                hay.contains("not support") ||
                hay.contains("does not support") ||
                hay.contains("doesn't support") ||
                hay.contains("don't support") ||
                hay.contains("not enabled") ||
                hay.contains("not allowed") ||
                hay.contains("not permitted") ||
                hay.contains("unexpected") ||
                hay.contains("unable to") ||
                hay.contains("cannot") ||
                hay.contains("invalid") ||
                hay.contains("unrecognized") ||
                hay.contains("unknown field") ||
                hay.contains("unknown parameter") ||
                hay.contains("extra inputs") ||
                hay.contains("additional properties") ||
                hay.contains("no endpoints found that support") ||
                hay.contains("validation error") ||
                hay.contains("field required") ||
                hay.contains("schema")
        }

        internal fun isToolsUnsupportedError(rawBody: String, parsedMsg: String?): Boolean {
            val hay = "$rawBody ${parsedMsg.orEmpty()}".lowercase()
            val mentionsTools = hay.contains("tool") || hay.contains("function")
            return mentionsTools && containsUnsupportedPhrase(hay)
        }

        internal fun isReasoningEffortUnsupportedError(rawBody: String, parsedMsg: String?): Boolean {
            val hay = "$rawBody ${parsedMsg.orEmpty()}".lowercase()
            val mentionsReasoning = hay.contains("reasoning_effort") ||
                hay.contains("reasoning.effort") ||
                hay.contains("reasoning effort")
            return mentionsReasoning && containsUnsupportedPhrase(hay)
        }

        internal fun isContextLengthError(rawBody: String, parsedMsg: String?): Boolean {
            val hay = "$rawBody ${parsedMsg.orEmpty()}".lowercase()
            return hay.contains("context length") ||
                hay.contains("context_length") ||
                hay.contains("maximum context") ||
                hay.contains("max_context") ||
                hay.contains("too many tokens") ||
                hay.contains("token limit") ||
                hay.contains("prompt is too long") ||
                hay.contains("input is too long") ||
                hay.contains("exceeds the limit") ||
                hay.contains("request too large") ||
                hay.contains("context window")
        }

        fun trimConversationWindow(messages: List<ChatTurnDto>, maxTurns: Int = 16): List<ChatTurnDto> {
            val mapped = messages
                .filter {
                    it.content.isNotBlank() ||
                        !it.tool_calls.isNullOrEmpty() ||
                        it.imageDataUrls.isNotEmpty()
                }
                .takeLast(maxTurns.coerceAtLeast(1))
                .map {
                    val safeRole = when (it.role) {
                        "assistant" -> "assistant"
                        "tool" -> "tool"
                        else -> "user"
                    }
                    val contentLimit = it.maxContentChars ?: if (safeRole == "tool") 16_000 else 4_500
                    ChatTurnDto(
                        role = safeRole,
                        content = it.content.take(contentLimit),
                        tool_calls = it.tool_calls,
                        tool_call_id = it.tool_call_id,
                        imageDataUrls = it.imageDataUrls,
                        maxContentChars = it.maxContentChars
                    )
                }
                .toMutableList()

            // Avoid orphan tool messages at the start of the window if an assistant(tool_calls) turn was trimmed off
            while (mapped.isNotEmpty() && mapped.first().role == "tool") {
                mapped.removeAt(0)
            }
            return mapped
        }

        fun normalizeTurnsForLlm(messages: List<ChatTurnDto>): List<ChatTurnDto> {
            if (messages.isEmpty()) return emptyList()
            val result = mutableListOf<ChatTurnDto>()
            for (turn in messages) {
                // Skip leading assistant/tool messages (such as synthetic welcome greeting)
                // so providers requiring user-first alternation do not return 400 BadRequest.
                if (result.isEmpty() && turn.role != "user") {
                    continue
                }
                val prev = result.lastOrNull()
                val canMergeUsers = prev != null &&
                    prev.role == "user" &&
                    turn.role == "user" &&
                    prev.tool_calls.isNullOrEmpty() &&
                    turn.tool_calls.isNullOrEmpty()
                val canMergeAssistants = prev != null &&
                    prev.role == "assistant" &&
                    turn.role == "assistant" &&
                    prev.tool_calls.isNullOrEmpty() &&
                    turn.tool_calls.isNullOrEmpty()

                if (canMergeUsers || canMergeAssistants) {
                    val mergeLimit = maxOf(6_000, prev!!.maxContentChars ?: 0, turn.maxContentChars ?: 0)
                    val mergedContent = listOf(prev.content.trim(), turn.content.trim())
                        .filter { it.isNotEmpty() }
                        .joinToString("\n\n")
                        .take(mergeLimit)
                    val mergedImages = (prev.imageDataUrls + turn.imageDataUrls).distinct()
                    result[result.lastIndex] = prev.copy(
                        content = mergedContent,
                        imageDataUrls = mergedImages,
                        maxContentChars = mergeLimit.takeIf { it > 6_000 }
                    )
                } else {
                    result.add(turn)
                }
            }
            return result
        }

        fun splitTextAndTtsTag(full: String): Triple<String, String, String> {
            val ttsMatch = TTS_CAPTURE_REGEX.find(full)
            if (ttsMatch != null) {
                val lang = TtsLanguagePreset.normalizeCode(ttsMatch.groupValues[1], "")
                val tts = ttsMatch.groupValues[2].trim()
                val text = full.replace(TTS_STRIP_REGEX, "").replace(JA_STRIP_REGEX, "").trim()
                return Triple(text, tts, lang)
            }
            val jaMatch = JA_CAPTURE_REGEX.find(full)
            val jaTts = jaMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val text = full.replace(JA_STRIP_REGEX, "").replace(TTS_STRIP_REGEX, "").trim()
            return Triple(text, jaTts, if (jaTts.isNotEmpty()) TtsLanguagePreset.JAPANESE else "")
        }

        fun buildTtsLanguageRule(ttsLanguage: String): String {
            val lang = TtsLanguagePreset.normalizeCode(ttsLanguage)
            if (lang == TtsLanguagePreset.INDONESIAN || lang == TtsLanguagePreset.AUTO) {
                return """

ATURAN SUARA DWIBAHASA (TTS Tutor & Percakapan):
1. Gunakan bahasa Indonesia secara default; namun jika pengguna berbicara/menulis dalam bahasa Inggris utuh atau meminta ngobrol dalam bahasa Inggris, balas langsung dalam bahasa Inggris yang natural.
2. Saat kamu mencontohkan, menerjemahkan, atau membalas dengan kalimat/frasa utuh dalam bahasa asing (misalnya bahasa Inggris atau Jepang), bungkus bagian bahasa asing tersebut dengan [TTS_SEG:kode_bahasa]...[/TTS_SEG], contoh: Untuk meminta garam dengan sopan, Tuan bisa bilang "[TTS_SEG:en]Could you pass the salt, please?[/TTS_SEG]", atau untuk balasan penuh berbahasa Inggris: "[TTS_SEG:en]I'm doing great, thank you for asking![/TTS_SEG]".
3. Teks di dalam [TTS_SEG:...] tetap tampil normal untuk dibaca pengguna; jangan membungkus kata serapan tunggal di tengah kalimat Indonesia, cukup kalimat/ujaran bahasa asing utuh yang perlu dilafalkan native."""
            }

            val langDesc = when (lang) {
                TtsLanguagePreset.JAPANESE -> "bahasa Jepang natural bergaya sopan (memanggil pengguna \"ご主人様\")"
                TtsLanguagePreset.ENGLISH -> "bahasa Inggris natural yang hangat dan sopan"
                else -> "bahasa target berkode '$lang' yang natural dan sopan"
            }
            return """

ATURAN WAJIB (format output & suara TTS '$lang'):
1. Tulis jawabanmu yang terlihat oleh pengguna dalam bahasa Indonesia seperti biasa.
2. Di baris paling akhir (setelah tag [EXPR:...]), tambahkan versi lisan terjemahan jawaban tersebut dalam $langDesc, dibungkus [TTS:$lang]...[/TTS].
3. Isi [TTS:$lang]...[/TTS] harus bersih tanpa markdown, tanpa romaji/transliterasi tambahan, dan tanpa emoji."""
        }
    }
}
