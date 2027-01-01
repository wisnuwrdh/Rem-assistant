package com.ecosystemku.assistant.domain.asisten

import android.content.Context
import android.content.SharedPreferences
import com.ecosystemku.assistant.data.audio.CallBargeInVadHelpers
import com.ecosystemku.assistant.data.audio.TtsAudioManager
import com.ecosystemku.assistant.data.audio.TtsEngineMode
import com.ecosystemku.assistant.data.audio.TtsLanguagePreset
import com.ecosystemku.assistant.data.kg.BehavioralSignalSync
import com.ecosystemku.assistant.data.kg.KnowledgeGraphRepository
import com.ecosystemku.assistant.data.local.ApiKeyStore
import com.ecosystemku.assistant.data.local.ChatChoicesCodec
import com.ecosystemku.assistant.data.local.ChatContextTraceCodec
import com.ecosystemku.assistant.data.local.ChatContextTraceItem
import com.ecosystemku.assistant.data.local.ChatDao
import com.ecosystemku.assistant.data.local.ChatMessageEntity
import com.ecosystemku.assistant.data.local.ConversationSummaryEntity
import com.ecosystemku.assistant.data.local.SkillJsonListCodec
import com.ecosystemku.assistant.data.local.UserMemoryDao
import com.ecosystemku.assistant.data.local.UserMemoryEntity
import com.ecosystemku.assistant.data.network.ChatSseClient
import com.ecosystemku.assistant.data.network.ChatStreamEvent
import com.ecosystemku.assistant.data.network.ChatTurnDto
import com.ecosystemku.assistant.data.network.DirectLlmClient
import com.ecosystemku.assistant.data.network.ExistingFactDto
import com.ecosystemku.assistant.data.network.ExistingKgNodeDto
import com.ecosystemku.assistant.data.network.LlmToolCallDto
import com.ecosystemku.assistant.data.network.MemoryClient
import com.ecosystemku.assistant.data.network.MemoryProfileData
import com.ecosystemku.assistant.data.network.ReasoningEffortPreset
import com.ecosystemku.assistant.data.network.RemToolDefinitions
import com.ecosystemku.assistant.data.network.SseTagParser
import com.ecosystemku.assistant.data.network.ToolCallMapper
import com.ecosystemku.assistant.data.network.ToolCallMode
import com.ecosystemku.assistant.device.DeviceActionEvent
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.util.Locale

data class OrchestratorSnapshot(
    val profileName: String,
    val memoryProfile: MemoryProfileData,
    val isMuted: Boolean,
    val ttsEngineMode: TtsEngineMode = TtsEngineMode.AUTO,
    val autoLearnMemory: Boolean,
    val kgMicroQuestionsEnabled: Boolean,
    val skillsEnabled: Boolean,
    val currentExpression: String,
    val deviceLocationOptIn: Boolean,
    val toolCallMode: ToolCallMode,
    val maxTokens: Int,
    val reasoningEffort: ReasoningEffortPreset = ReasoningEffortPreset.AUTO,
    val isStageHidden: Boolean = false,
    val suppressChatAudio: Boolean = false,
    val isTemporaryChat: Boolean = false,
    val temporaryActiveSkillIds: List<String> = emptyList(),
    val pinnedSkillIds: Set<String> = emptySet(),
    val activeCostumeName: String? = null,
    val activeParticleLabel: String? = null,
    val stageWallpaperLabel: String? = null,
    val availableCostumeNames: List<String> = emptyList(),
    val customStyleInstructions: String = ""
)

interface OrchestratorUiCallbacks {
    fun getSnapshot(): OrchestratorSnapshot
    fun setThinking(thinking: Boolean)
    fun setThinkingStatus(status: String)
    fun setStreamingText(text: String)
    fun setErrorMessage(message: String?)
    fun setPendingOpenApp(app: String?)
    fun setLearningMemory(learning: Boolean)
    fun applyExpression(name: String, autoRevert: Boolean)
    fun showBanner(message: String)
    fun onMemoryMutated(forceRefresh: Boolean)
    fun onDevicePermissionNeeded(event: DeviceActionEvent.RequestPermission)
    fun onTemporaryAssistantMessage(message: ChatMessageEntity) {}
    fun onTemporaryActiveSkillsChanged(skillIds: List<String>) {}
    fun onCallAssistantMessageSaved(messageId: Long, fullContent: String) {}
    fun resetIdleTimer()
    fun hideIdleBubble()
}

class RemChatOrchestrator(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val asistenPrefs: SharedPreferences,
    private val chatDao: ChatDao,
    private val userMemoryDao: UserMemoryDao,
    private val kgRepository: KnowledgeGraphRepository,
    private val behavioralSignalSync: BehavioralSignalSync,
    private val sseClient: ChatSseClient,
    private val memoryClient: MemoryClient,
    private val audioManager: TtsAudioManager,
    private val promptBuilder: RemPromptBuilder,
    private val searchEngine: LocalArchiveSearchEngine,
    private val actionDispatcher: RemActionDispatcher,
    private val callbacks: OrchestratorUiCallbacks,
    private val subAppContextProvider: SubAppContextProvider
) {
    @Volatile
    var lastBehavioralKgSyncAt: Long = 0L

    private val recentChatClipsLock = Any()
    private val recentChatClips = ArrayDeque<String>()

    private fun capabilityPrefKey(prefix: String, forVision: Boolean = false): String? {
        val cfg = DirectLlmClient.resolveActiveConfig(
            forVision = forVision,
            useActiveChatProfile = true
        ) ?: return null
        return "${prefix}_${cfg.url}_${cfg.model}"
    }

    private fun shouldUseNativeTools(mode: ToolCallMode, forVision: Boolean = false): Boolean {
        return when (mode) {
            ToolCallMode.TEXT_TAGS_ONLY -> false
            ToolCallMode.NATIVE_TOOLS -> true
            ToolCallMode.AUTO -> {
                val key = capabilityPrefKey("tool_unsupported", forVision) ?: return true
                !asistenPrefs.getBoolean(key, false)
            }
        }
    }

    private fun markToolsUnsupported(forVision: Boolean = false) {
        val key = capabilityPrefKey("tool_unsupported", forVision) ?: return
        asistenPrefs.edit().putBoolean(key, true).apply()
    }

    private fun isReasoningEffortSupported(forVision: Boolean = false): Boolean {
        val key = capabilityPrefKey("reasoning_unsupported", forVision) ?: return true
        return !asistenPrefs.getBoolean(key, false)
    }

    private fun markReasoningEffortUnsupported(forVision: Boolean = false) {
        val key = capabilityPrefKey("reasoning_unsupported", forVision) ?: return
        asistenPrefs.edit().putBoolean(key, true).apply()
    }

    suspend fun buildHistoryTurns(
        messages: List<ChatMessageEntity>,
        directInjectMaxChars: Int = com.ecosystemku.assistant.data.local.ChatDocumentProcessor.DIRECT_INJECT_MAX_CHARS
    ): List<ChatTurnDto> {
        val decodedAttachments = messages.map {
            com.ecosystemku.assistant.data.local.ChatAttachmentsCodec.decode(it.attachmentsJson)
        }
        val imageFilesPerMsg = decodedAttachments.map { files ->
            files.filter { com.ecosystemku.assistant.data.local.ChatAttachmentStorage.isImageAttachment(it) }
        }
        val docFilesPerMsg = decodedAttachments.map { files ->
            files.filter { com.ecosystemku.assistant.data.local.ChatAttachmentStorage.isDocumentAttachment(it) }
        }
        val imageTurnIndices = imageFilesPerMsg.indices
            .filter { imageFilesPerMsg[it].isNotEmpty() }
            .takeLast(2)
            .toSet()
        val lastDocTurnIdx = docFilesPerMsg.indexOfLast { it.isNotEmpty() }

        return messages.mapIndexed { idx, msg ->
            val imageFiles = imageFilesPerMsg[idx]
            val docFiles = docFilesPerMsg[idx]
            val dataUrls = if (idx in imageTurnIndices && imageFiles.isNotEmpty()) {
                imageFiles.mapNotNull { filename ->
                    com.ecosystemku.assistant.data.local.ChatAttachmentStorage.encodeBase64DataUrl(
                        appContext,
                        filename
                    )
                }
            } else {
                emptyList()
            }

            val isActiveDocTurn = docFiles.isNotEmpty() &&
                idx == lastDocTurnIdx &&
                (messages.lastIndex - idx) <= 4 &&
                msg.role == "user"
            val docSection = if (docFiles.isNotEmpty()) {
                if (isActiveDocTurn) {
                    val preparedDocs = docFiles.mapNotNull { filename ->
                        com.ecosystemku.assistant.data.local.ChatAttachmentStorage.readPreparedDocument(
                            appContext,
                            filename
                        )
                    }
                    if (preparedDocs.isNotEmpty()) {
                        com.ecosystemku.assistant.data.local.ChatDocumentProcessor.buildActiveTurnDocumentSection(
                            docs = preparedDocs,
                            maxDirectTotalChars = directInjectMaxChars
                        )
                    } else {
                        docFiles.joinToString("\n") { filename ->
                            "[Lampiran dokumen tidak dapat dibaca: ${com.ecosystemku.assistant.data.local.ChatAttachmentStorage.displayNameForAttachment(filename)}]"
                        }
                    }
                } else {
                    docFiles.map { filename ->
                        val prepared = com.ecosystemku.assistant.data.local.ChatAttachmentStorage.readPreparedDocument(
                            appContext,
                            filename
                        )
                        if (prepared != null) {
                            com.ecosystemku.assistant.data.local.ChatDocumentProcessor.buildHistoryDocumentStub(prepared)
                        } else {
                            "[Lampiran dokumen sebelumnya: ${com.ecosystemku.assistant.data.local.ChatAttachmentStorage.displayNameForAttachment(filename)}]"
                        }
                    }.joinToString("\n")
                }
            } else ""

            val effectiveContent = when {
                docSection.isNotEmpty() && msg.content.isBlank() -> {
                    if (isActiveDocTurn) {
                        "Tolong baca dan analisis dokumen terlampir ini.\n\n$docSection"
                    } else {
                        docSection
                    }
                }
                docSection.isNotEmpty() -> "${msg.content}\n\n$docSection"
                msg.content.isBlank() && imageFiles.isNotEmpty() && dataUrls.isEmpty() -> "[Lampiran gambar sebelumnya]"
                else -> msg.content
            }

            ChatTurnDto(
                role = msg.role,
                content = effectiveContent,
                imageDataUrls = dataUrls,
                attachedDocumentFilenames = docFiles,
                rawUserText = msg.content,
                maxContentChars = if (docSection.isNotEmpty() && isActiveDocTurn) {
                    maxOf(16_000, effectiveContent.length + 512)
                } else {
                    null
                }
            )
        }
    }

    suspend fun streamReply(
        sessionId: Long,
        sourceUserMsgId: Long,
        historyOverride: List<ChatTurnDto>? = null,
        isCallMode: Boolean = false,
        isTemporaryChat: Boolean = false,
        docFilesOverride: List<String> = emptyList()
    ) {
        if (!ApiKeyStore.isChatLlmConfigured(appContext)) {
            callbacks.setErrorMessage("LLM belum diatur. Isi Base URL, Model, & API Key di Setelan.")
            return
        }

        callbacks.resetIdleTimer()
        callbacks.hideIdleBubble()
        audioManager.stop()

        callbacks.setStreamingText("")
        callbacks.setErrorMessage(null)
        callbacks.setThinkingStatus("Menyusun konteks & keahlian...")
        callbacks.setThinking(true)
        callbacks.applyExpression("thinking", autoRevert = false)

        val snap0 = callbacks.getSnapshot()
        val isVoiceSuppressed = snap0.isMuted || (snap0.suppressChatAudio && !isCallMode)
        val rawSourceMessages = if (historyOverride == null) {
            chatDao.getRecentBySessionDesc(sessionId, RAW_HISTORY_WINDOW_SIZE).reversed()
        } else null
        var baseRecent = historyOverride ?: buildHistoryTurns(rawSourceMessages.orEmpty())
        val hasVisionInputs = baseRecent.any { it.imageDataUrls.isNotEmpty() }

        val dbSessionDocFiles = if (!isTemporaryChat && sessionId > 0L) {
            chatDao.getSessionAttachmentsJsonDesc(sessionId)
                .flatMap { raw ->
                    com.ecosystemku.assistant.data.local.ChatAttachmentsCodec.decode(raw)
                        .filter { com.ecosystemku.assistant.data.local.ChatAttachmentStorage.isDocumentAttachment(it) }
                }
        } else {
            emptyList()
        }
        val recentDocFiles = baseRecent
            .asReversed()
            .flatMap { it.attachedDocumentFilenames }
        val sessionDocFiles = (recentDocFiles + docFilesOverride + dbSessionDocFiles).distinct()
        val hasSessionDocuments = sessionDocFiles.isNotEmpty()
        val sessionDocDisplayNames = sessionDocFiles
            .map { com.ecosystemku.assistant.data.local.ChatAttachmentStorage.displayNameForAttachment(it) }
            .distinct()
        val loadedDocCache = mutableMapOf<String, com.ecosystemku.assistant.data.local.PreparedDocument?>()

        suspend fun getLoadedSessionDocs(): List<com.ecosystemku.assistant.data.local.PreparedDocument> {
            return sessionDocFiles.mapNotNull { filename ->
                if (!loadedDocCache.containsKey(filename)) {
                    loadedDocCache[filename] = com.ecosystemku.assistant.data.local.ChatAttachmentStorage
                        .readPreparedDocument(appContext, filename)
                }
                loadedDocCache[filename]
            }
        }

        val conversationTurns = baseRecent.toMutableList()
        val accumulatedSearch = StringBuilder()
        var docContextFallbackUsed = false
        var actionRetryCorrection: String? = null
        var parsedResult: SseTagParser.ParsedFinal? = null
        var finalDoneTts = ""
        var finalDoneTtsLang = ""
        var finalSpeechSource = ""
        var useNativeTools = shouldUseNativeTools(snap0.toolCallMode, forVision = hasVisionInputs)
        val hasSpeechTts = audioManager.isSpeechTtsReady()
        val activeTtsLang = audioManager.getActiveLanguageCode()
        val localPiperBilingualEn = !isVoiceSuppressed &&
            audioManager.isLocalPiperPrimary() &&
            audioManager.getLocalPiperStatus().hasEnglishModel
        val effectivePromptTtsLang = if (!isVoiceSuppressed && hasSpeechTts) {
            activeTtsLang
        } else {
            TtsLanguagePreset.INDONESIAN
        }
        val isStreamingLanguage = effectivePromptTtsLang == TtsLanguagePreset.INDONESIAN ||
            effectivePromptTtsLang == TtsLanguagePreset.AUTO
        val streamSpeech = !isVoiceSuppressed && hasSpeechTts && isStreamingLanguage
        val speechSplitter = if (streamSpeech) {
            CallSentenceSplitter(minFirstChunkChars = 22, minFollowupChunkChars = 110)
        } else null
        var speechStreamStarted = false

        fun resetCallStreamForRetry() {
            if (speechStreamStarted) {
                audioManager.stopTts()
                speechStreamStarted = false
            }
            speechSplitter?.reset()
        }

        var executedWriteRoundResult: ActionDispatchResult? = null
        var writeToolSummaryForPrompt: String? = null
        var searchRound = 0
        var recoveryAttempts = 0
        var correctionAttempts = 0
        val effectiveReasoningPreset = if (isCallMode) ReasoningEffortPreset.LOW else snap0.reasoningEffort
        var useReasoningEffort: String? = effectiveReasoningPreset.apiValue?.takeIf {
            isReasoningEffortSupported(forVision = hasVisionInputs)
        }
        var effectiveMaxTokens = effectiveReasoningPreset.effectiveMaxTokens(snap0.maxTokens)
        val sessionSkillIds = linkedSetOf<String>().apply {
            if (isTemporaryChat) addAll(snap0.temporaryActiveSkillIds)
        }
        val traceItems = mutableListOf<ChatContextTraceItem>()
        var lastSpecificStepStatus = ""

        var hasPersistedInitialSkills = false
        var loadedSkillViaTool = false
        var skillTurnMatchedTopic = false
        val idleTurnsPrefKey = if (!isTemporaryChat && sessionId > 0L) {
            "asisten_skill_idle_turns_$sessionId"
        } else null
        val initialSkillIdleTurns = idleTurnsPrefKey?.let { asistenPrefs.getInt(it, 0) } ?: 0
        val lastUserText = baseRecent.lastOrNull { it.role == "user" }
            ?.let { it.rawUserText ?: it.content }
        val explicitSkillDismissal = com.ecosystemku.assistant.data.skills.RemSkillSelector
            .isExplicitSkillDismissal(lastUserText.orEmpty())
        val promptTurnCache = PromptTurnCache()
        var savedAssistantMsgId: Long? = null

        try {
        for (step in 0..8) {
            val snap = callbacks.getSnapshot()
            val subCtx = resolveTurnSubAppContext(promptTurnCache, subAppContextProvider)
            val effectiveCorrection = listOfNotNull(
                writeToolSummaryForPrompt,
                actionRetryCorrection
            ).joinToString("\n\n").takeIf { it.isNotBlank() }

            val builtPrompt = promptBuilder.buildPersonalizedPromptWithMeta(
                PromptBuildRequest(
                    sessionId = sessionId,
                    currentUserMsgId = sourceUserMsgId,
                    profileName = snap.profileName,
                    memoryProfile = snap.memoryProfile,
                    kgMicroQuestionsEnabled = snap.kgMicroQuestionsEnabled,
                    skillsEnabled = snap.skillsEnabled,
                    totalKronikCount = subCtx.totalKronikCount,
                    cuciMoneyState = subCtx.cuciMoneyState,
                    idekuState = subCtx.idekuState,
                    dailyOsState = subCtx.dailyOsState,
                    useNativeTools = useNativeTools && executedWriteRoundResult == null,
                    searchContextOverride = accumulatedSearch.toString().takeIf { it.isNotBlank() },
                    forbidMoreSearch = searchRound >= (if (hasSessionDocuments) 5 else 3),
                    actionRetryCorrection = effectiveCorrection,
                    isCallMode = isCallMode,
                    ttsLanguage = effectivePromptTtsLang,
                    localPiperBilingualEn = localPiperBilingualEn,
                    isTemporaryReadOnly = isTemporaryChat,
                    currentUserTextOverride = if (isTemporaryChat) lastUserText else null,
                    sessionDocumentDisplayNames = sessionDocDisplayNames,
                    temporarySkillIds = if (isTemporaryChat) sessionSkillIds.toList() else emptyList(),
                    pinnedSkillIds = snap.pinnedSkillIds,
                    skillIdleTurns = initialSkillIdleTurns,
                    activeSkillIdsOverride = if (loadedSkillViaTool) sessionSkillIds.toList() else null,
                    turnCache = promptTurnCache,
                    activeCostumeName = snap.activeCostumeName,
                    activeParticleLabel = snap.activeParticleLabel,
                    stageWallpaperLabel = snap.stageWallpaperLabel,
                    isStageHidden = snap.isStageHidden,
                    availableCostumeNames = snap.availableCostumeNames,
                    customStyleInstructions = snap.customStyleInstructions
                )
            )
            if (step == 0) {
                skillTurnMatchedTopic = builtPrompt.hasTopicRelevantSkillTurn
                sessionSkillIds.clear()
                sessionSkillIds.addAll(builtPrompt.resolvedSkillIds)
                if (explicitSkillDismissal && builtPrompt.resolvedSkillIds.isEmpty()) {
                    if (isTemporaryChat) {
                        callbacks.onTemporaryActiveSkillsChanged(emptyList())
                    } else if (sessionId > 0L) {
                        chatDao.updateActiveSkills(sessionId, SkillJsonListCodec.encode(emptyList()))
                    }
                    idleTurnsPrefKey?.let { asistenPrefs.edit().putInt(it, 0).apply() }
                    hasPersistedInitialSkills = true
                }
                val initialTraces = buildInitialTraceItems(builtPrompt)
                traceItems.addAll(initialTraces)
                lastSpecificStepStatus = formatInitialContextStatus(
                    skillTitles = initialTraces.filter { it.kind == "skill" }.map { it.label },
                    refCount = initialTraces.count { it.kind == "ref" },
                    kronikTraces = initialTraces.filter { it.kind == "kronik" }
                )
            }
            val personalizedPrompt = builtPrompt.systemPrompt

            val rawAcc = StringBuilder()
            var finalDoneText = ""
            var roundDoneTts = ""
            var roundDoneTtsLang = ""
            var doneToolCalls: List<LlmToolCallDto> = emptyList()
            var streamErr: String? = null
            var toolsRejected = false
            var reasoningRejected = false
            var isEmptyResponseErr = false
            var hitTokenLimitErr = false
            var contextTooLongErr = false

            val hasToolHistoryInTurns = conversationTurns.any {
                !it.tool_calls.isNullOrEmpty() || it.role == "tool"
            }
            val includeManageSkill = snap.skillsEnabled &&
                com.ecosystemku.assistant.data.skills.RemSkillSelector.shouldIncludeManageSkill(
                    activeSkillIds = (sessionSkillIds + snap.pinnedSkillIds).distinct(),
                    userMessage = lastUserText.orEmpty()
                )
            val maxAllowedSearchRounds = if (hasSessionDocuments) 5 else 3
            val rawToolsForTurn = if (useNativeTools && (executedWriteRoundResult == null || hasToolHistoryInTurns)) {
                RemToolDefinitions.toolsForContext(
                    isTemporary = isTemporaryChat,
                    includeManageSkill = includeManageSkill,
                    includeReadDocument = hasSessionDocuments
                )
            } else null
            val activeTools = if (rawToolsForTurn != null && searchRound >= maxAllowedSearchRounds) {
                rawToolsForTurn.filterNot {
                    it.function.name == "search_archive" ||
                        it.function.name == "read_url" ||
                        it.function.name == "load_skill" ||
                        it.function.name == "read_document"
                }.takeIf { it.isNotEmpty() && hasToolHistoryInTurns }
            } else {
                rawToolsForTurn
            }

            val preStepStatus = when {
                recoveryAttempts > 0 -> "Mencoba ulang koneksi..."
                correctionAttempts > 0 -> "Menyempurnakan jawaban..."
                executedWriteRoundResult != null -> "Menyusun konfirmasi aksi..."
                searchRound > 0 -> lastSpecificStepStatus.ifBlank { "Membaca hasil arsip & menyusun jawaban..." }
                else -> lastSpecificStepStatus.ifBlank { "Menunggu respons Rem..." }
            }
            callbacks.setThinkingStatus(preStepStatus)

            val adaptiveTemperature = resolveAdaptiveTemperature(
                userMessage = lastUserText.orEmpty(),
                hasSessionDocuments = hasSessionDocuments,
                hasAccumulatedSearch = accumulatedSearch.isNotBlank(),
                isCorrectionOrWriteConfirm = correctionAttempts > 0 || executedWriteRoundResult != null,
                isCallMode = isCallMode
            )

            sseClient.streamChat(
                messages = conversationTurns,
                systemPrompt = personalizedPrompt,
                currentExpression = snap.currentExpression,
                ttsLanguage = effectivePromptTtsLang,
                maxTokens = effectiveMaxTokens,
                tools = activeTools,
                toolChoice = if (activeTools != null) "auto" else null,
                reasoningEffort = useReasoningEffort,
                temperature = adaptiveTemperature
            ).collect { event ->
                when (event) {
                    is ChatStreamEvent.Thinking -> {
                        callbacks.setThinkingStatus("Rem sedang berpikir...")
                    }
                    is ChatStreamEvent.PreparingTool -> {
                        callbacks.setThinkingStatus(toolPreparingLabel(event.toolName))
                    }
                    is ChatStreamEvent.Delta -> {
                        rawAcc.append(event.text)
                        val rawSoFar = rawAcc.toString()
                        val visible = SseTagParser.visibleTextDuringStream(rawSoFar)
                        if (visible.isNotEmpty()) {
                            callbacks.setThinkingStatus("")
                            callbacks.setStreamingText(visible)
                        }
                        if (speechSplitter != null) {
                            val speechStreamable = SseTagParser.extractSpeechStreamText(rawSoFar)
                            if (speechStreamable.isNotEmpty()) {
                                val sentences = speechSplitter.appendVisible(speechStreamable)
                                if (sentences.isNotEmpty()) {
                                    if (!speechStreamStarted) {
                                        audioManager.startSpeechStream(inCall = isCallMode)
                                        speechStreamStarted = true
                                    }
                                    sentences.forEach { audioManager.enqueueSpeechSentence(it) }
                                }
                            }
                        }
                    }
                    is ChatStreamEvent.Done -> {
                        finalDoneText = event.text
                        roundDoneTts = event.tts
                        roundDoneTtsLang = event.ttsLanguage
                        doneToolCalls = event.toolCalls
                    }
                    is ChatStreamEvent.Error -> {
                        streamErr = event.message
                        toolsRejected = event.toolsUnsupported
                        reasoningRejected = event.reasoningUnsupported
                        isEmptyResponseErr = event.isEmptyResponse
                        hitTokenLimitErr = event.hitTokenLimit
                        contextTooLongErr = event.contextTooLong
                    }
                }
            }

            if (streamErr != null) {
                if (contextTooLongErr &&
                    hasSessionDocuments &&
                    !docContextFallbackUsed &&
                    rawSourceMessages != null
                ) {
                    docContextFallbackUsed = true
                    baseRecent = buildHistoryTurns(
                        messages = rawSourceMessages,
                        directInjectMaxChars = com.ecosystemku.assistant.data.local.ChatDocumentProcessor.COMPACT_FALLBACK_MAX_CHARS
                    )
                    conversationTurns.clear()
                    conversationTurns.addAll(baseRecent)
                    resetCallStreamForRetry()
                    callbacks.setStreamingText("")
                    callbacks.setThinkingStatus("Menyesuaikan ukuran dokumen untuk konteks model...")
                    continue
                }
                if (toolsRejected && snap.toolCallMode == ToolCallMode.AUTO && useNativeTools) {
                    markToolsUnsupported(forVision = hasVisionInputs)
                    useNativeTools = false
                    conversationTurns.clear()
                    conversationTurns.addAll(baseRecent)
                    resetCallStreamForRetry()
                    callbacks.setStreamingText("")
                    callbacks.setThinkingStatus("Beralih ke mode kompatibel...")
                    continue
                }
                if (reasoningRejected && useReasoningEffort != null) {
                    markReasoningEffortUnsupported(forVision = hasVisionInputs)
                    useReasoningEffort = null
                    resetCallStreamForRetry()
                    callbacks.setStreamingText("")
                    callbacks.setThinkingStatus("Menyesuaikan kompatibilitas model...")
                    continue
                }
                if (hitTokenLimitErr && effectiveMaxTokens < 4096 && recoveryAttempts < 2) {
                    recoveryAttempts++
                    effectiveMaxTokens = 4096
                    resetCallStreamForRetry()
                    callbacks.setStreamingText("")
                    callbacks.setThinkingStatus("Menambah batas token & mencoba ulang...")
                    continue
                }
                if ((isEmptyResponseErr || hitTokenLimitErr) && recoveryAttempts < 2) {
                    recoveryAttempts++
                    if (useNativeTools) {
                        useNativeTools = false
                        conversationTurns.clear()
                        conversationTurns.addAll(baseRecent)
                        effectiveMaxTokens = maxOf(effectiveMaxTokens, 2400)
                        resetCallStreamForRetry()
                        callbacks.setStreamingText("")
                        callbacks.setThinkingStatus("Mencoba ulang tanpa tool native...")
                        continue
                    }
                    if (!hasVisionInputs) {
                        callbacks.setThinkingStatus("Mencoba ulang lewat jalur cadangan...")
                        val ttsRule = ChatSseClient.buildTtsLanguageRule(effectivePromptTtsLang)
                        val fallbackSys = if (ttsRule.isNotEmpty()) personalizedPrompt + ttsRule else personalizedPrompt
                        val fallbackTurns = buildList {
                            add(ChatTurnDto(role = "system", content = fallbackSys))
                            addAll(
                                ChatSseClient.normalizeTurnsForLlm(
                                    ChatSseClient.trimConversationWindow(conversationTurns, maxTurns = 16)
                                )
                            )
                        }
                        val directRes = DirectLlmClient.complete(
                            httpClient = sseClient.httpClient,
                            messages = fallbackTurns,
                            temperature = 0.7,
                            maxTokens = maxOf(effectiveMaxTokens, 2400),
                            useActiveChatProfile = true
                        )
                        val directText = directRes.getOrNull()?.trim().orEmpty()
                        if (directText.isNotEmpty()) {
                            val (splitText, splitTts, splitLang) = ChatSseClient.splitTextAndTtsTag(directText)
                            finalDoneText = splitText
                            roundDoneTts = splitTts
                            roundDoneTtsLang = splitLang
                            doneToolCalls = emptyList()
                            streamErr = null
                        }
                    }
                }
                if (streamErr != null) {
                    val writeFallback = executedWriteRoundResult?.let(::buildWriteFallbackReply)
                    if (writeFallback != null) {
                        parsedResult = SseTagParser.ParsedFinal(cleanText = writeFallback, expression = null)
                        finalDoneTts = ""
                        finalDoneTtsLang = ""
                        finalSpeechSource = writeFallback
                        break
                    }
                    resetCallStreamForRetry()
                    if (callbacks.getSnapshot().currentExpression == "thinking") {
                        callbacks.applyExpression("none", autoRevert = false)
                    }
                    callbacks.setThinkingStatus("")
                    callbacks.setStreamingText("")
                    callbacks.setThinking(false)
                    callbacks.setErrorMessage("Gagal menghubungi server: $streamErr")
                    return
                }
            }

            if (!hasPersistedInitialSkills) {
                hasPersistedInitialSkills = true
                if (isTemporaryChat) {
                    callbacks.onTemporaryActiveSkillsChanged(sessionSkillIds.toList())
                } else if (sessionId > 0L) {
                    chatDao.updateActiveSkills(sessionId, SkillJsonListCodec.encode(sessionSkillIds.toList()))
                }
            }

            val rawCombinedText = finalDoneText.ifBlank { rawAcc.toString() }
            val textParsed = SseTagParser.parseFinal(rawCombinedText)
            val leakedToolCalls = if (doneToolCalls.isEmpty()) {
                SseTagParser.extractLeakedToolCalls(rawCombinedText)
            } else {
                emptyList()
            }
            val effectiveToolCalls = if (doneToolCalls.isNotEmpty()) doneToolCalls else leakedToolCalls
            val mappedTools = ToolCallMapper.mapToolCalls(effectiveToolCalls)
            val candidateParsed = ToolCallMapper.mergeIntoParsedFinal(textParsed, mappedTools)

            val searchActs = candidateParsed.searchActions
            val maxSearchRounds = if (hasSessionDocuments && searchActs.any { it.scope == "doc" }) 5 else 3
            if (searchActs.isNotEmpty()) {
                if (searchRound < maxSearchRounds) {
                    searchRound++
                    resetCallStreamForRetry()
                    val firstAct = searchActs.first()
                    val queryLabel = if (firstAct.query.isNotBlank()) ": ${firstAct.query}" else ""
                    val statusLabel = when (firstAct.scope) {
                        "url" -> "Membaca halaman URL..."
                        "skills" -> "Membuka panduan keahlian..."
                        "doc" -> "Membaca dokumen lampiran..."
                        "stress_test" -> "Menjalankan simulasi dampak..."
                        else -> "Mencari arsip ${firstAct.scope}$queryLabel..."
                    }
                    callbacks.setStreamingText("")
                    callbacks.setThinkingStatus(statusLabel)
                    if (!isCallMode) {
                        audioManager.playBundledAssetClip("ack_2.mp3")
                    }

                    val searchResultsForCalls = mutableListOf<String>()
                    val roundTraces = mutableListOf<ChatContextTraceItem>()
                    searchActs.forEach { searchAct ->
                        val searchResult = if (searchAct.scope == "doc") {
                            val docs = getLoadedSessionDocs()
                            val docRes = com.ecosystemku.assistant.data.local.ChatDocumentProcessor.queryDocuments(
                                docs = docs,
                                rawQuery = searchAct.query
                            )
                            val docTraces = docRes.matches.map { match ->
                                ChatContextTraceItem(
                                    kind = "doc",
                                    label = match.displayName.take(60),
                                    detail = "Bagian ${match.chunkIndex} · ${match.sectionTitle}".take(100)
                                )
                            }.ifEmpty {
                                docRes.matchedFiles.map { fname ->
                                    ChatContextTraceItem(kind = "doc", label = fname.take(60))
                                }
                            }
                            ArchiveSearchResult(
                                output = docRes.output,
                                traceItems = docTraces
                            )
                        } else {
                            searchEngine.searchWithMeta(
                                scope = searchAct.scope,
                                rawQuery = searchAct.query,
                                cuciMoneyState = subCtx.cuciMoneyState,
                                linkkuState = subCtx.linkkuState,
                                idekuState = subCtx.idekuState,
                                dailyOsState = subCtx.dailyOsState,
                                deviceLocationOptIn = snap.deviceLocationOptIn,
                                onDevicePermissionNeeded = callbacks::onDevicePermissionNeeded,
                                userMessageContext = lastUserText.orEmpty()
                            )
                        }
                        val outputLimit = when (searchAct.scope) {
                            "doc" -> com.ecosystemku.assistant.data.local.ChatDocumentProcessor.MAX_READ_OUTPUT_CHARS
                            "skills" -> 5800
                            else -> 2800
                        }
                        val searchOutput = searchResult.output.take(outputLimit)
                        roundTraces.addAll(searchResult.traceItems)
                        traceItems.addAll(searchResult.traceItems)
                        if (searchResult.activatedSkillIds.isNotEmpty()) {
                            loadedSkillViaTool = true
                        }
                        if (searchResult.activatedSkillIds.isNotEmpty() &&
                            com.ecosystemku.assistant.data.skills.RemSkillSelector.SKILL_DIGITAL_TWIN !in sessionSkillIds
                        ) {
                            val merged = (searchResult.activatedSkillIds + sessionSkillIds).distinct().take(2)
                            if (merged != sessionSkillIds.toList()) {
                                sessionSkillIds.clear()
                                sessionSkillIds.addAll(merged)
                                if (isTemporaryChat) {
                                    callbacks.onTemporaryActiveSkillsChanged(merged)
                                } else if (sessionId > 0L) {
                                    chatDao.updateActiveSkills(sessionId, SkillJsonListCodec.encode(merged))
                                }
                            }
                        }
                        val section = "### Pencarian [${searchAct.scope} | \"${searchAct.query}\"]\n$searchOutput\n\n"
                        val maxAccChars = if (hasSessionDocuments) 32_000 else 6_500
                        val keepTailChars = if (hasSessionDocuments) 16_000 else 2_500
                        if (accumulatedSearch.length + section.length > maxAccChars) {
                            val trimmedPrev = accumulatedSearch.toString().takeLast(keepTailChars)
                            accumulatedSearch.setLength(0)
                            accumulatedSearch.append(trimmedPrev)
                        }
                        accumulatedSearch.append(section)
                        searchResultsForCalls.add(searchOutput)
                    }
                    lastSpecificStepStatus = formatSearchFoundStatus(roundTraces)
                    if (lastSpecificStepStatus.isNotBlank()) {
                        callbacks.setThinkingStatus(lastSpecificStepStatus)
                    }

                    val searchToolCalls = doneToolCalls.filter {
                        it.function.name == "search_archive" ||
                            it.function.name == "read_url" ||
                            it.function.name == "load_skill" ||
                            it.function.name == "read_document" ||
                            it.function.name == "stress_test"
                    }
                    if (searchToolCalls.isNotEmpty() && useNativeTools) {
                        conversationTurns.add(
                            ChatTurnDto(
                                role = "assistant",
                                content = finalDoneText,
                                tool_calls = searchToolCalls
                            )
                        )
                        searchToolCalls.forEachIndexed { idx, tc ->
                            val resStr = searchResultsForCalls.getOrElse(idx) {
                                searchResultsForCalls.lastOrNull().orEmpty()
                            }
                            conversationTurns.add(
                                ChatTurnDto(
                                    role = "tool",
                                    content = resStr,
                                    tool_call_id = tc.id
                                )
                            )
                        }
                    }

                    actionRetryCorrection = null
                    callbacks.setStreamingText("")
                    continue
                } else if (candidateParsed.cleanText.isBlank() && recoveryAttempts < 2) {
                    recoveryAttempts++
                    useNativeTools = false
                    conversationTurns.clear()
                    conversationTurns.addAll(baseRecent)
                    resetCallStreamForRetry()
                    callbacks.setStreamingText("")
                    callbacks.setThinkingStatus("Merangkum hasil pencarian...")
                    continue
                }
            }

            // Jika LLM hanya memanggil tool mutasi tanpa teks jawaban akhir, eksekusi sekarang lalu minta balasan teks natural (diblokir di Mode Temporary).
            val nonSearchToolCalls = effectiveToolCalls.filter {
                it.function.name != "search_archive" &&
                    it.function.name != "read_url" &&
                    it.function.name != "load_skill" &&
                    it.function.name != "read_document"
            }
            if (!isTemporaryChat &&
                nonSearchToolCalls.isNotEmpty() &&
                candidateParsed.cleanText.isBlank() &&
                executedWriteRoundResult == null &&
                step < 6
            ) {
                callbacks.setStreamingText("")
                callbacks.setThinkingStatus("Menjalankan aksi ke database...")
                val dispatchRes = actionDispatcher.dispatch(
                    parsed = candidateParsed,
                    sourceUserMsgId = sourceUserMsgId,
                    cuciState = subCtx.cuciMoneyState,
                    sessionId = sessionId,
                    deferExternalLaunches = true
                )
                executedWriteRoundResult = dispatchRes
                if (dispatchRes.didMutateModuleAction || dispatchRes.didRealizeWishlist) {
                    promptTurnCache.invalidateSubAppContext()
                }
                if (dispatchRes.didMutateMemory) {
                    callbacks.onMemoryMutated(dispatchRes.didRequestProfileSummarize)
                }
                dispatchRes.bannerMessage?.let(callbacks::showBanner)

                if (dispatchRes.didLaunchExternalIntent) {
                    parsedResult = candidateParsed
                    finalDoneTts = roundDoneTts
                    finalDoneTtsLang = roundDoneTtsLang
                    finalSpeechSource = finalDoneText.ifBlank { rawAcc.toString() }
                    callbacks.setStreamingText("")
                    break
                }

                val toolSummaryText = buildString {
                    if (dispatchRes.executedSummaries.isNotEmpty()) {
                        append("Berhasil dieksekusi: ").append(dispatchRes.executedSummaries.joinToString("; "))
                    }
                    if (dispatchRes.ambiguousHints.isNotEmpty()) {
                        if (isNotEmpty()) append("\n")
                        append("Target ambigu (tanyakan ke Tuan / sertakan [CHOICES:single|...]): ")
                        append(dispatchRes.ambiguousHints.joinToString("; "))
                    }
                    if (isEmpty()) {
                        append("Target tidak ditemukan di database sehingga belum ada perubahan.")
                    }
                }
                writeToolSummaryForPrompt = "Hasil eksekusi aksi barusan: $toolSummaryText. JANGAN panggil tool lagi; langsung sampaikan jawaban akhir yang natural untuk Tuan."
                if (useNativeTools && doneToolCalls.isNotEmpty()) {
                    conversationTurns.add(
                        ChatTurnDto(
                            role = "assistant",
                            content = "",
                            tool_calls = nonSearchToolCalls.filter { tc -> doneToolCalls.any { it.id == tc.id } }
                        )
                    )
                    nonSearchToolCalls.filter { tc -> doneToolCalls.any { it.id == tc.id } }.forEach { tc ->
                        conversationTurns.add(
                            ChatTurnDto(
                                role = "tool",
                                content = "$toolSummaryText\n(Aksi selesai. Jangan panggil tool lagi; langsung balas Tuan dalam teks.)",
                                tool_call_id = tc.id
                            )
                        )
                    }
                }
                callbacks.setStreamingText("")
                continue
            }

            if (candidateParsed.choices == null &&
                !candidateParsed.hasAnyWriteAction() &&
                executedWriteRoundResult == null &&
                SseTagParser.claimsPendingSearch(candidateParsed.cleanText) &&
                correctionAttempts < 2 &&
                searchRound < (if (hasSessionDocuments) 5 else 3)
            ) {
                correctionAttempts++
                resetCallStreamForRetry()
                actionRetryCorrection =
                    "KOREKSI WAJIB: Jawabanmu hanya bilang 'bentar/cari dulu' tanpa memanggil pencarian arsip atau pembacaan dokumen. JANGAN menulis basa-basi menunggu. Jika butuh mencari data atau membaca bagian dokumen, langsung panggil tool `search_archive` / `read_document` atau keluarkan tag [SEARCH:...]; jika data sudah ada di atas, langsung jawab lengkap."
                callbacks.setStreamingText("")
                callbacks.setThinkingStatus("Meminta pencarian arsip langsung...")
                continue
            }

            if (!isTemporaryChat &&
                candidateParsed.choices == null &&
                !candidateParsed.hasAnyWriteAction() &&
                executedWriteRoundResult == null &&
                SseTagParser.claimsActionPerformed(candidateParsed.cleanText) &&
                correctionAttempts < 2
            ) {
                correctionAttempts++
                resetCallStreamForRetry()
                actionRetryCorrection =
                    "KOREKSI WAJIB: Jawabanmu sebelumnya mengklaim sudah mencatat/menyimpan/mengubah data, tetapi TIDAK memanggil tool maupun menyertakan tag aksi tersembunyi yang valid. Tanpa tool/tag tersebut, database TIDAK berubah. Jika data sudah cukup, ulangi jawabanmu sekarang DENGAN memanggil tool atau tag aksi yang benar; jika masih kurang detail, tanyakan klarifikasi tanpa mengaku sudah mencatat."
                callbacks.setStreamingText("")
                callbacks.setThinkingStatus("Memastikan aksi tersimpan ke database...")
                continue
            }

            if (candidateParsed.cleanText.isBlank() &&
                !candidateParsed.hasAnyWriteAction() &&
                correctionAttempts < 2 &&
                step < 6
            ) {
                correctionAttempts++
                resetCallStreamForRetry()
                if (useNativeTools) {
                    useNativeTools = false
                    conversationTurns.clear()
                    conversationTurns.addAll(baseRecent)
                }
                actionRetryCorrection =
                    "KOREKSI WAJIB: Jawabanmu sebelumnya kosong (hanya tag tersembunyi/tool tanpa teks). Sekarang WAJIB tulis balasan teks bahasa Indonesia yang jelas untuk Tuan."
                callbacks.setStreamingText("")
                callbacks.setThinkingStatus("Menyusun ulang balasan...")
                continue
            }

            parsedResult = candidateParsed
            finalDoneTts = roundDoneTts
            finalDoneTtsLang = roundDoneTtsLang
            finalSpeechSource = finalDoneText.ifBlank { rawAcc.toString() }
            break
        }

        val parsed = parsedResult ?: executedWriteRoundResult
            ?.let(::buildWriteFallbackReply)
            ?.let { fallback -> SseTagParser.ParsedFinal(cleanText = fallback, expression = null) }
            ?: run {
                resetCallStreamForRetry()
                if (callbacks.getSnapshot().currentExpression == "thinking") {
                    callbacks.applyExpression("none", autoRevert = false)
                }
                callbacks.setThinkingStatus("")
                callbacks.setStreamingText("")
                callbacks.setThinking(false)
                callbacks.setErrorMessage("Gagal menghubungi server: Respons AI kosong")
                return
            }
        val snapEnd = callbacks.getSnapshot()
        val replyText = parsed.cleanText
        val expr = parsed.expression
        val choicesJson = ChatChoicesCodec.encode(parsed.choices)

        val roundDispatch = if (isTemporaryChat) {
            val allowedStageOnly = filterTemporaryAllowedParsed(parsed)
            if (allowedStageOnly.deviceActions.isNotEmpty()) {
                val res = actionDispatcher.dispatch(
                    parsed = allowedStageOnly,
                    sourceUserMsgId = sourceUserMsgId,
                    cuciState = CuciMoneyUiState(),
                    sessionId = sessionId,
                    deferExternalLaunches = true
                )
                res.bannerMessage?.let(callbacks::showBanner)
                res
            } else {
                ActionDispatchResult()
            }
        } else if (executedWriteRoundResult == null) {
            val subCtxEnd = resolveTurnSubAppContext(promptTurnCache, subAppContextProvider)
            val res = actionDispatcher.dispatch(
                parsed = parsed,
                sourceUserMsgId = sourceUserMsgId,
                cuciState = subCtxEnd.cuciMoneyState,
                sessionId = sessionId,
                deferExternalLaunches = true
            )
            if (res.didMutateModuleAction || res.didRealizeWishlist) {
                promptTurnCache.invalidateSubAppContext()
            }
            if (res.didMutateMemory) {
                callbacks.onMemoryMutated(res.didRequestProfileSummarize)
            }
            res.bannerMessage?.let(callbacks::showBanner)
            res
        } else {
            executedWriteRoundResult
        }

        val didMutateModuleAction = roundDispatch.didMutateModuleAction
        val didRealizeWishlist = roundDispatch.didRealizeWishlist
        val hadWriteIntent = hasWriteActions(parsed) || executedWriteRoundResult != null
        val blockedInTemporary = isWriteBlockedInTemporary(isTemporaryChat, parsed)

        val finalized = finalizeReplyAndSpeech(
            replyText = replyText,
            isTemporaryChat = isTemporaryChat,
            blockedInTemporary = blockedInTemporary,
            roundDispatch = roundDispatch,
            hadWriteIntent = hadWriteIntent,
            didMutateModuleAction = didMutateModuleAction,
            hasChoices = parsed.choices != null,
            hasAccumulatedSearch = accumulatedSearch.isNotBlank()
        )
        finalized.bannerMessage?.let(callbacks::showBanner)
        val finalReplyText = finalized.displayText

        if (finalReplyText.isNotEmpty()) {
            val replyTs = System.currentTimeMillis()
            val assistantMsg = ChatMessageEntity(
                sessionId = sessionId,
                role = "assistant",
                content = finalReplyText,
                expressionTag = expr,
                createdAt = replyTs,
                choicesJson = choicesJson,
                contextTraceJson = ChatContextTraceCodec.encode(
                    com.ecosystemku.assistant.data.local.ChatContextTraceData(
                        items = traceItems,
                        actions = roundDispatch.receipts
                    )
                )
            )
            if (isTemporaryChat) {
                callbacks.onTemporaryAssistantMessage(assistantMsg)
            } else {
                val insertedId = chatDao.insert(assistantMsg)
                savedAssistantMsgId = insertedId
                chatDao.touchSession(sessionId, replyTs)
                if (isCallMode) {
                    callbacks.onCallAssistantMessageSaved(insertedId, finalReplyText)
                }
            }
        }

        if (idleTurnsPrefKey != null) {
            val hasAutoSticky = sessionSkillIds.any {
                it !in snapEnd.pinnedSkillIds &&
                    it != com.ecosystemku.assistant.data.skills.RemSkillSelector.SKILL_ARCHITECT &&
                    it != com.ecosystemku.assistant.data.skills.RemSkillSelector.SKILL_DIGITAL_TWIN
            }
            val nextIdleTurns = when {
                loadedSkillViaTool || explicitSkillDismissal || !hasAutoSticky || skillTurnMatchedTopic -> 0
                else -> initialSkillIdleTurns + 1
            }
            asistenPrefs.edit().putInt(idleTurnsPrefKey, nextIdleTurns).apply()
        }

        val lastUserMsg = baseRecent.lastOrNull { it.role == "user" }
            ?.let { it.rawUserText ?: it.content }
            .orEmpty()
        val didOpenApp = parsed.openApp in setOf("kronik", "linkku", "cucimoney", "ideku", "dailyos") &&
            SseTagParser.shouldAllowOpenApp(lastUserMsg, parsed.openApp.orEmpty())
        if (didOpenApp && !isCallMode) {
            callbacks.setPendingOpenApp(parsed.openApp)
        }

        if (expr != null) {
            callbacks.applyExpression(expr, autoRevert = expr != "none")
        } else if (callbacks.getSnapshot().currentExpression == "thinking") {
            callbacks.applyExpression("none", autoRevert = false)
        }

        if (finalized.speechOverride != null) {
            resetCallStreamForRetry()
        }
        val finalSpeechStreamable = finalized.speechOverride
            ?: SseTagParser.extractSpeechStreamText(finalSpeechSource).ifBlank { finalReplyText }
        val effectiveDoneTts = if (finalized.speechOverride != null) "" else finalDoneTts
        val effectiveDoneTtsLang = if (finalized.speechOverride != null) "" else finalDoneTtsLang

        if (roundDispatch.didLaunchExternalIntent) {
            resetCallStreamForRetry()
            audioManager.stop()
            if (roundDispatch.externalLaunchEvents.isNotEmpty()) {
                actionDispatcher.emitDeviceEvents(roundDispatch.externalLaunchEvents)
            }
        } else if (isCallMode) {
            if (finalReplyText.isNotBlank()) {
                if (streamSpeech) {
                    val tail = speechSplitter?.flushTail(finalSpeechStreamable) ?: finalSpeechStreamable
                    if (!speechStreamStarted) {
                        audioManager.startSpeechStream(inCall = true)
                        speechStreamStarted = true
                    }
                    audioManager.finishSpeechStream(tail, fallbackClip = null)
                } else if (hasSpeechTts && !isVoiceSuppressed) {
                    resetCallStreamForRetry()
                    val ttsTarget = effectiveDoneTts.ifBlank { finalSpeechStreamable }
                    val targetLang = effectiveDoneTtsLang.ifBlank { activeTtsLang }
                    audioManager.playTts(
                        text = ttsTarget,
                        targetLanguage = targetLang,
                        needsTranslation = effectiveDoneTts.isBlank() && !isStreamingLanguage,
                        fallbackClip = null,
                        fallbackIndonesianText = finalSpeechStreamable
                    )
                } else {
                    resetCallStreamForRetry()
                }
            } else {
                resetCallStreamForRetry()
            }
        } else {
            val isFirstTurnInSession = baseRecent.count { it.role == "user" } <= 1
            val isReturnAfterGap = if (isFirstTurnInSession && !isTemporaryChat) {
                val prevUserTs = runCatching {
                    chatDao.getLatestCreatedAtByRoleExcludingId("user", sourceUserMsgId)
                }.getOrNull()
                prevUserTs != null && (System.currentTimeMillis() - prevUserTs) >= 4L * 60L * 60L * 1000L
            } else {
                false
            }
            val didWarn = blockedInTemporary ||
                roundDispatch.ambiguousHints.isNotEmpty() ||
                (hadWriteIntent && !didMutateModuleAction)
            val fallbackClip = selectChatVoiceClip(
                userMessage = lastUserMsg,
                replyText = finalReplyText,
                expression = expr,
                didRealizeWishlist = didRealizeWishlist,
                didMutateAction = didMutateModuleAction,
                didWarn = didWarn,
                didOpenApp = didOpenApp,
                hasChoices = parsed.choices != null,
                isFirstTurn = isFirstTurnInSession,
                isReturnAfterGap = isReturnAfterGap
            )
            val isChatSuppressed = snap0.suppressChatAudio && !isCallMode
            if (isChatSuppressed) {
                resetCallStreamForRetry()
            } else if (snap0.isMuted) {
                resetCallStreamForRetry()
                if (fallbackClip.isNotBlank()) {
                    audioManager.playBundledAssetClip(fallbackClip)
                }
            } else if (speechStreamStarted && finalReplyText.isNotBlank()) {
                val tail = speechSplitter?.flushTail(finalSpeechStreamable)
                audioManager.finishSpeechStream(tail, fallbackClip = fallbackClip)
            } else {
                resetCallStreamForRetry()
                val ttsTarget = effectiveDoneTts.ifBlank { finalSpeechStreamable }
                val targetLang = effectiveDoneTtsLang.ifBlank { activeTtsLang }
                if (ttsTarget.isNotBlank() || fallbackClip.isNotBlank()) {
                    audioManager.playTts(
                        text = ttsTarget,
                        targetLanguage = targetLang,
                        needsTranslation = effectiveDoneTts.isBlank() && !isStreamingLanguage,
                        fallbackClip = fallbackClip,
                        fallbackIndonesianText = finalSpeechStreamable
                    )
                }
            }
        }
        if (!roundDispatch.didLaunchExternalIntent && roundDispatch.externalLaunchEvents.isNotEmpty()) {
            actionDispatcher.emitDeviceEvents(roundDispatch.externalLaunchEvents)
        }

        callbacks.setThinkingStatus("")
        callbacks.setStreamingText("")
        callbacks.setThinking(false)

        if (!isTemporaryChat && snapEnd.autoLearnMemory && finalReplyText.isNotEmpty()) {
            extractAndPersistMemories(
                sourceMessageId = sourceUserMsgId,
                sessionId = sessionId,
                didMutateModuleAction = didMutateModuleAction
            )
        }
        if (!isTemporaryChat && finalReplyText.isNotEmpty()) {
            compactSessionIfNeeded(sessionId = sessionId)
        }
        } catch (cancelEx: CancellationException) {
            if (isCallMode && !isTemporaryChat && savedAssistantMsgId == null) {
                val spokenSoFar = audioManager.getSpokenTextSnapshot()
                if (spokenSoFar.isNotBlank()) {
                    val interruptedContent = CallBargeInVadHelpers.buildInterruptedAssistantContent(spokenSoFar)
                    withContext(NonCancellable) {
                        val interruptedTs = System.currentTimeMillis()
                        runCatching {
                            val insertedId = chatDao.insert(
                                ChatMessageEntity(
                                    sessionId = sessionId,
                                    role = "assistant",
                                    content = interruptedContent,
                                    createdAt = interruptedTs
                                )
                            )
                            chatDao.touchSession(sessionId, interruptedTs)
                            callbacks.onCallAssistantMessageSaved(insertedId, interruptedContent)
                        }
                    }
                }
            }
            throw cancelEx
        }
    }

    fun syncKnowledgeGraphNow(profileName: String) {
        lastBehavioralKgSyncAt = System.currentTimeMillis()
    }

    private fun readLastExtractedMsgId(sessionId: Long): Long {
        val raw = asistenPrefs.getString(PREF_MEM_LAST_EXTRACTED_IDS, null).orEmpty()
        if (raw.isBlank()) return 0L
        val targetPrefix = "$sessionId:"
        return raw.split(',')
            .firstOrNull { it.startsWith(targetPrefix) }
            ?.substringAfter(':')
            ?.toLongOrNull()
            ?: 0L
    }

    private fun writeLastExtractedMsgId(sessionId: Long, msgId: Long) {
        if (msgId <= 0L) return
        val currentMax = readLastExtractedMsgId(sessionId)
        val nextId = maxOf(currentMax, msgId)
        val raw = asistenPrefs.getString(PREF_MEM_LAST_EXTRACTED_IDS, null).orEmpty()
        val entries = raw.split(',')
            .mapNotNull { part ->
                val sid = part.substringBefore(':', "").toLongOrNull() ?: return@mapNotNull null
                val mid = part.substringAfter(':', "").toLongOrNull() ?: return@mapNotNull null
                if (sid == sessionId) null else sid to mid
            }
            .toMutableList()
        entries.add(sessionId to nextId)
        val bounded = entries.takeLast(40).joinToString(",") { "${it.first}:${it.second}" }
        asistenPrefs.edit().putString(PREF_MEM_LAST_EXTRACTED_IDS, bounded).apply()
    }

    private fun extractAndPersistMemories(
        sourceMessageId: Long,
        sessionId: Long,
        didMutateModuleAction: Boolean = false
    ) {
        scope.launch {
            callbacks.setLearningMemory(true)
            try {
                val recentEntities = (if (sessionId > 0L) chatDao.getRecentBySessionDesc(sessionId, 6) else chatDao.getRecentDesc(6))
                    .reversed()
                if (recentEntities.isEmpty()) return@launch

                val lastExtractedId = readLastExtractedMsgId(sessionId)
                val (contextEntities, newEntities) = when {
                    lastExtractedId > 0L ->
                        recentEntities.filter { it.id <= lastExtractedId }.takeLast(4) to
                            recentEntities.filter { it.id > lastExtractedId }
                    sourceMessageId > 0L ->
                        recentEntities.filter { it.id < sourceMessageId }.takeLast(4) to
                            recentEntities.filter { it.id >= sourceMessageId }
                    else ->
                        recentEntities.dropLast(2).takeLast(4) to
                            recentEntities.takeLast(2)
                }
                if (newEntities.none { it.role == "user" }) return@launch

                val activeSessTitle = if (sessionId > 0L) chatDao.getSessionById(sessionId)?.title.orEmpty() else ""
                val isKenaliSession = activeSessTitle.contains("Kenali Aku", ignoreCase = true)
                val maxNewId = newEntities.maxOfOrNull { it.id } ?: 0L
                val newUserTexts = newEntities.filter { it.role == "user" }.map { it.content }
                if (MemoryClient.shouldSkipExtraction(newUserTexts, isKenaliSession = isKenaliSession)) {
                    writeLastExtractedMsgId(sessionId, maxNewId)
                    return@launch
                }

                val combinedTurns = (contextEntities + newEntities)
                    .map { ChatTurnDto(role = it.role, content = it.content) }
                val queryText = newUserTexts.joinToString(" ")

                val activeMemories = userMemoryDao.getActiveMemories().toMutableList()
                val existing = MemoryClient.selectExistingFactsForExtraction(
                    activeMemories = activeMemories,
                    queryText = queryText,
                    limit = MemoryClient.MAX_EXISTING_FACTS_FOR_EXTRACT
                ).map { ExistingFactDto(factKey = it.factKey, factValue = it.factValue) }
                val existingKgNodes = kgRepository.getActiveNodeHints(35)
                    .map { ExistingKgNodeDto(nodeKey = it.nodeKey, nodeType = it.nodeType, label = it.label) }

                val result = memoryClient.extractMemories(
                    messages = combinedTurns,
                    existingFacts = existing,
                    existingKgNodes = existingKgNodes,
                    newTurnCount = newEntities.size,
                    newUserText = queryText
                ) ?: return@launch

                writeLastExtractedMsgId(sessionId, maxNewId)

                var memoryChanged = false
                result.deleteKeys.forEach { delKey ->
                    if (actionDispatcher.deprecateMemoryByKeyOrQuery(delKey, exactKeyOnly = true) > 0) memoryChanged = true
                }
                result.facts.forEach { fact ->
                    if (fact.factKey.isNotBlank() && fact.factValue.isNotBlank()) {
                        val duplicate = MemoryClient.findNearDuplicateFact(fact, activeMemories)
                        if (duplicate != null) return@forEach
                        userMemoryDao.upsertByFactKey(
                            category = fact.category,
                            factKey = fact.factKey,
                            factValue = fact.factValue,
                            confidence = fact.confidence,
                            sourceMessageId = sourceMessageId
                        )
                        val existingIdx = activeMemories.indexOfFirst { it.factKey.equals(fact.factKey, ignoreCase = true) }
                        val updatedEntity = UserMemoryEntity(
                            id = if (existingIdx >= 0) activeMemories[existingIdx].id else 0L,
                            category = fact.category,
                            factKey = fact.factKey,
                            factValue = fact.factValue,
                            confidence = fact.confidence,
                            sourceMessageId = sourceMessageId
                        )
                        if (existingIdx >= 0) {
                            activeMemories[existingIdx] = updatedEntity
                        } else {
                            activeMemories.add(updatedEntity)
                        }
                        memoryChanged = true
                    }
                }
                val summary = result.summary?.trim().orEmpty()
                if (summary.length > 8 && !didMutateModuleAction && recentEntities.size >= 4) {
                    val lastSummaryEntity = userMemoryDao.getLatestSummaries(1).firstOrNull()
                    val tooSoon = lastSummaryEntity != null &&
                        !isKenaliSession &&
                        (System.currentTimeMillis() - lastSummaryEntity.createdAt) < 300_000L
                    if (!tooSoon && !summary.equals(lastSummaryEntity?.summaryText, ignoreCase = true)) {
                        userMemoryDao.insertSummary(
                            ConversationSummaryEntity(
                                summaryText = summary,
                                turnCount = recentEntities.size
                            )
                        )
                    }
                }
                val profileName = callbacks.getSnapshot().profileName
                if (result.triples.isNotEmpty()) {
                    kgRepository.recordTriples(
                        profileName = profileName,
                        triples = result.triples,
                        sourceType = "chat",
                        weightBoost = 0.7f,
                        sourceRef = "chat:session=$sessionId:msg=$sourceMessageId"
                    )
                }
                val nowSync = System.currentTimeMillis()
                if (nowSync - lastBehavioralKgSyncAt >= 6 * 60 * 60_000L) {
                    runCatching {
                        behavioralSignalSync.syncAll(profileName)
                        lastBehavioralKgSyncAt = nowSync
                        val lastCompactAt = asistenPrefs.getLong("asisten_kg_last_compact_at", 0L)
                        if (nowSync - lastCompactAt >= 7L * 24L * 60L * 60L * 1000L) {
                            kgRepository.compactOldDeprecatedNodes(olderThanDays = 90)
                            asistenPrefs.edit().putLong("asisten_kg_last_compact_at", nowSync).apply()
                        }
                    }
                }
                if (memoryChanged) {
                    callbacks.onMemoryMutated(false)
                }
            } finally {
                callbacks.setLearningMemory(false)
            }
        }
    }

    private fun compactSessionIfNeeded(sessionId: Long) {
        if (sessionId <= 0L || !ApiKeyStore.isLlmConfigured(appContext)) return
        scope.launch {
            runCatching {
                if (chatDao.countBySession(sessionId) <= RAW_HISTORY_WINDOW_SIZE) return@launch
                val allMsgs = chatDao.getBySessionAsc(sessionId)
                if (allMsgs.size <= RAW_HISTORY_WINDOW_SIZE) return@launch
                val overflowMsgs = allMsgs.dropLast(RAW_HISTORY_WINDOW_SIZE)
                val overflowCount = overflowMsgs.size
                val session = chatDao.getSessionById(sessionId) ?: return@launch
                val alreadySummarized = session.summarizedCount.coerceIn(0, overflowCount)
                val hasSummary = !session.rollingSummary.isNullOrBlank()
                if (hasSummary && (overflowCount - alreadySummarized) < 2) return@launch

                val slice = if (hasSummary) {
                    overflowMsgs.drop(alreadySummarized).takeLast(20)
                } else {
                    overflowMsgs.takeLast(16)
                }
                if (slice.isEmpty()) return@launch

                val turns = slice.map { ChatTurnDto(role = it.role, content = it.content) }
                val compacted = memoryClient.compactSessionMessages(session.rollingSummary, turns)
                if (!compacted.isNullOrBlank()) {
                    chatDao.updateRollingSummary(sessionId, compacted, overflowCount)
                }
            }
        }
    }

    private fun selectChatVoiceClip(
        userMessage: String,
        replyText: String,
        expression: String?,
        didRealizeWishlist: Boolean,
        didMutateAction: Boolean,
        didWarn: Boolean,
        didOpenApp: Boolean,
        hasChoices: Boolean,
        isFirstTurn: Boolean,
        isReturnAfterGap: Boolean
    ): String {
        val pool = RemVoiceClipSelector.resolveCandidatePool(
            ChatVoiceClipContext(
                userMessage = userMessage,
                replyText = replyText,
                expression = expression,
                didRealizeWishlist = didRealizeWishlist,
                didMutateAction = didMutateAction,
                didWarn = didWarn,
                didOpenApp = didOpenApp,
                hasChoices = hasChoices,
                isFirstTurn = isFirstTurn,
                isReturnAfterGap = isReturnAfterGap,
                hourOfDay = LocalDateTime.now().hour
            )
        )
        return synchronized(recentChatClipsLock) {
            RemVoiceClipSelector.pickWithoutRecentRepeat(
                pool = pool,
                recentKeys = recentChatClips,
                maxHistory = RemVoiceClipSelector.CHAT_HISTORY_LIMIT
            ) { it }
        }
    }

    private fun toolPreparingLabel(toolName: String): String {
        return when (toolName.trim().lowercase(Locale.ROOT)) {
            "load_skill" -> "Membuka panduan keahlian..."
            "read_document" -> "Membaca dokumen lampiran..."
            "search_archive" -> "Menyiapkan pencarian arsip..."
            "read_url" -> "Menyiapkan pembacaan URL..."
            "manage_skill" -> "Menyusun skill & referensi..."
            "manage_cucimoney" -> "Menyiapkan aksi CuciMoney+..."
            "manage_dailyos" -> "Menyiapkan aksi Daily OS..."
            "manage_kronik" -> "Menyiapkan catatan Kronik..."
            "manage_ideku" -> "Menyiapkan aksi IdeKu..."
            "manage_linkku" -> "Menyiapkan bookmark LinkKu..."
            "manage_memory_kg" -> "Memperbarui memori & Otak Digital..."
            "device_action" -> "Menyiapkan aksi perangkat..."
            else -> "Menyiapkan aksi..."
        }
    }

    companion object {
        const val RAW_HISTORY_WINDOW_SIZE = 16
        private const val PREF_MEM_LAST_EXTRACTED_IDS = "asisten_mem_last_extracted_msg_ids"

        fun hasWriteActions(parsed: SseTagParser.ParsedFinal): Boolean =
            parsed.hasAnyWriteAction()

        fun isTemporaryAllowedDeviceAction(action: SseTagParser.DeviceChatAction): Boolean =
            action is SseTagParser.DeviceChatAction.SetStageCostume ||
                action is SseTagParser.DeviceChatAction.SetStageParticle ||
                action is SseTagParser.DeviceChatAction.SetStageHidden

        fun filterTemporaryAllowedParsed(parsed: SseTagParser.ParsedFinal): SseTagParser.ParsedFinal =
            SseTagParser.ParsedFinal(
                cleanText = "",
                expression = null,
                deviceActions = parsed.deviceActions.filter(::isTemporaryAllowedDeviceAction)
            )

        fun isWriteBlockedInTemporary(
            isReadOnlyTemporary: Boolean,
            parsed: SseTagParser.ParsedFinal
        ): Boolean {
            if (!isReadOnlyTemporary) return false
            val hasNonStageDeviceAction = parsed.deviceActions.any { !isTemporaryAllowedDeviceAction(it) }
            return parsed.memoryActions.isNotEmpty() ||
                parsed.kgActions.isNotEmpty() ||
                parsed.kronikActions.isNotEmpty() ||
                parsed.linkkuActions.isNotEmpty() ||
                parsed.cuciActions.isNotEmpty() ||
                parsed.idekuActions.isNotEmpty() ||
                parsed.dailyOsActions.isNotEmpty() ||
                parsed.skillActions.isNotEmpty() ||
                hasNonStageDeviceAction
        }

        fun resolveAdaptiveTemperature(
            userMessage: String,
            hasSessionDocuments: Boolean,
            hasAccumulatedSearch: Boolean,
            isCorrectionOrWriteConfirm: Boolean,
            isCallMode: Boolean
        ): Double {
            if (isCallMode) return 0.72
            if (hasSessionDocuments || hasAccumulatedSearch || isCorrectionOrWriteConfirm) {
                return 0.35
            }
            val domains = RemPromptBuilder.detectFocusedDomains(userMessage)
            val isPrecisionDomain = (
                RemPromptBuilder.FocusDomain.CUCI in domains ||
                    RemPromptBuilder.FocusDomain.DEVICE in domains
                ) &&
                RemPromptBuilder.FocusDomain.IDEKU !in domains &&
                RemPromptBuilder.FocusDomain.KRONIK !in domains
            return if (isPrecisionDomain) 0.4 else 0.75
        }

        data class FinalizedReply(
            val displayText: String,
            val speechOverride: String? = null,
            val bannerMessage: String? = null
        )

        fun formatAmbiguousHintsForUser(hints: List<String>): String {
            return hints
                .map { it.replace(Regex("""\[id=[^\]]+]\s*"""), "").trim() }
                .filter { it.isNotEmpty() }
                .joinToString("; ")
        }

        fun buildWriteFallbackReply(dispatch: ActionDispatchResult): String? {
            if (dispatch.executedSummaries.isNotEmpty()) {
                if (dispatch.executedSummaries.size == 1) {
                    val only = dispatch.executedSummaries.first()
                    if (only.startsWith("Putar musik: ")) {
                        val target = only.removePrefix("Putar musik: ").trim()
                        return if (target.equals("acak", ignoreCase = true) || target.isBlank()) {
                            "Baik Tuan, Rem putarkan musik secara acak ya."
                        } else {
                            "Baik Tuan, langsung Rem putarkan $target ya."
                        }
                    }
                    if (only.startsWith("Kostum · ")) {
                        val target = only.removePrefix("Kostum · ").trim()
                        return "Baik Tuan, kostum sudah Rem ganti ke $target."
                    }
                }
                val nonNotePrefixes = listOf(
                    "Putar musik:",
                    "Kostum ·",
                    "Partikel panggung:",
                    "Sembunyikan panggung",
                    "Tampilkan panggung",
                    "Hentikan pemutaran",
                    "Jeda pemutaran",
                    "Lanjutkan pemutaran",
                    "Berikutnya",
                    "Sebelumnya",
                    "Suara alam",
                    "Matikan suara alam",
                    "Perangkat:"
                )
                val allNonNote = dispatch.executedSummaries.all { s ->
                    nonNotePrefixes.any { s.startsWith(it) }
                }
                return if (allNonNote) {
                    "Baik Tuan, sudah Rem jalankan: ${dispatch.executedSummaries.joinToString("; ")}."
                } else {
                    "Baik Tuan, sudah Rem catat ya: ${dispatch.executedSummaries.joinToString("; ")}."
                }
            }
            if (dispatch.ambiguousHints.isNotEmpty()) {
                return "Maaf Tuan, Rem menemukan beberapa item yang mirip (${formatAmbiguousHintsForUser(dispatch.ambiguousHints)}). Yang mana yang Tuan maksud?"
            }
            if (dispatch.didMutateModuleAction || dispatch.didLaunchExternalIntent) {
                return "Baik Tuan, permintaan sudah Rem bereskan."
            }
            return null
        }

        fun finalizeReplyAndSpeech(
            replyText: String,
            isTemporaryChat: Boolean,
            blockedInTemporary: Boolean,
            roundDispatch: ActionDispatchResult,
            hadWriteIntent: Boolean,
            didMutateModuleAction: Boolean,
            hasChoices: Boolean,
            hasAccumulatedSearch: Boolean
        ): FinalizedReply {
            if (blockedInTemporary) {
                return if (replyText.isBlank()) {
                    val msg = "Maaf Tuan, selama Mode Temporary aktif, Rem hanya bisa membaca tanpa menyimpan atau mengubah catatan apa pun ya."
                    FinalizedReply(displayText = msg, speechOverride = msg)
                } else {
                    val note = "Maaf Tuan, selama Mode Temporary aktif, perubahan datanya belum Rem simpan ya."
                    val speechOverride = if (SseTagParser.claimsActionPerformed(replyText)) note else null
                    FinalizedReply(
                        displayText = "$replyText\n\n$note",
                        speechOverride = speechOverride,
                        bannerMessage = "Mode Temporary: perubahan tidak disimpan"
                    )
                }
            }

            if (replyText.isBlank()) {
                val writeFallback = buildWriteFallbackReply(roundDispatch)
                if (writeFallback != null) {
                    return FinalizedReply(displayText = writeFallback, speechOverride = writeFallback)
                }
                if (hasAccumulatedSearch) {
                    val msg = "Maaf Tuan, Rem sudah sempat mengecek datanya, tapi masih kesulitan merangkum jawabannya. Coba ulangi dengan kata kunci yang lebih spesifik ya."
                    return FinalizedReply(displayText = msg, speechOverride = msg)
                }
                return FinalizedReply(displayText = "")
            }

            if (!isTemporaryChat && roundDispatch.ambiguousHints.isNotEmpty() && !didMutateModuleAction) {
                val hintsText = formatAmbiguousHintsForUser(roundDispatch.ambiguousHints)
                val clarification = "Supaya tidak salah ubah, yang Tuan maksud yang mana ya? ($hintsText)"
                val speechOverride = if (SseTagParser.claimsActionPerformed(replyText)) clarification else null
                return FinalizedReply(
                    displayText = "$replyText\n\n$clarification",
                    speechOverride = speechOverride,
                    bannerMessage = "Target ambigu — pilih item spesifik"
                )
            }

            if (!isTemporaryChat && hadWriteIntent && !didMutateModuleAction) {
                val notFoundNote = "Maaf Tuan, item yang dimaksud belum Rem temukan di catatan, jadi belum ada yang Rem ubah ya."
                val speechOverride = if (SseTagParser.claimsActionPerformed(replyText)) notFoundNote else null
                return FinalizedReply(
                    displayText = "$replyText\n\n$notFoundNote",
                    speechOverride = speechOverride,
                    bannerMessage = "Target tidak ditemukan — belum ada perubahan"
                )
            }

            if (!isTemporaryChat && !hadWriteIntent && !hasChoices && SseTagParser.claimsActionPerformed(replyText)) {
                val retryNote = "Maaf Tuan, perintahnya tadi belum sempat tereksekusi, jadi belum ada data yang tersimpan ya. Boleh ulangi sekali lagi dengan detail atau nominal yang jelas?"
                return FinalizedReply(
                    displayText = "$replyText\n\n$retryNote",
                    speechOverride = retryNote,
                    bannerMessage = "Belum tersimpan — silakan ulangi perintah"
                )
            }

            if (!hadWriteIntent && !hasChoices && SseTagParser.claimsPendingSearch(replyText)) {
                val searchNote = "Maaf Tuan, Rem belum berhasil menarik datanya. Boleh sebutkan nama buku, rentang bulan, atau kata kunci yang lebih spesifik?"
                return FinalizedReply(
                    displayText = "$replyText\n\n$searchNote",
                    speechOverride = searchNote,
                    bannerMessage = "Pencarian belum selesai — coba tanyakan lebih spesifik"
                )
            }

            return FinalizedReply(displayText = replyText)
        }

        fun buildInitialTraceItems(builtPrompt: BuiltPromptResult): List<ChatContextTraceItem> {
            val newlyActiveSet = builtPrompt.newlyActivatedSkillIds.toSet()
            val prevKeys = builtPrompt.previousAssistantTraceKeys
            val out = mutableListOf<ChatContextTraceItem>()

            builtPrompt.resolvedSkillIds.forEachIndexed { idx, skId ->
                if (skId !in newlyActiveSet) return@forEachIndexed
                val skTitle = builtPrompt.resolvedSkillTitles.getOrElse(idx) { skId }.take(60)
                val key = "skill|${skTitle.trim().lowercase()}"
                if (key !in prevKeys) {
                    out.add(ChatContextTraceItem(kind = "skill", label = skTitle, detail = skId))
                }
            }

            builtPrompt.retrievedReferences.forEach { chunk ->
                val isFromNewSkill = chunk.skillId in newlyActiveSet
                val hasStrongMatch = chunk.score > 0.25f
                if (!isFromNewSkill && !hasStrongMatch) return@forEach
                val fileLabel = chunk.fileName.take(60)
                val key = "ref|${fileLabel.trim().lowercase()}"
                if (key !in prevKeys) {
                    out.add(
                        ChatContextTraceItem(
                            kind = "ref",
                            label = fileLabel,
                            detail = "${chunk.skillTitle} · ${chunk.sectionTitle}".take(100)
                        )
                    )
                }
            }

            builtPrompt.preMatchedKronikTraces.forEach { item ->
                val key = "${item.kind.trim().lowercase()}|${item.label.trim().lowercase()}"
                if (key !in prevKeys) {
                    out.add(item)
                }
            }

            return ChatContextTraceCodec.normalizeItems(out)
        }

        fun formatInitialContextStatus(
            skillTitles: List<String>,
            refCount: Int,
            kronikTraces: List<ChatContextTraceItem>
        ): String {
            if (skillTitles.isNotEmpty()) {
                val skillLabel = skillTitles.take(2).joinToString(", ")
                return if (refCount > 0) {
                    "Memakai skill $skillLabel ($refCount ref)..."
                } else {
                    "Memakai skill $skillLabel..."
                }
            }
            if (kronikTraces.isNotEmpty()) {
                val firstTitle = kronikTraces.first().label.take(36)
                return if (kronikTraces.size > 1) {
                    "Membaca ${kronikTraces.size} jurnal Kronik (\"$firstTitle\", ...)..."
                } else {
                    "Membaca jurnal Kronik: \"$firstTitle\"..."
                }
            }
            return ""
        }

        fun formatSearchFoundStatus(traces: List<ChatContextTraceItem>): String {
            if (traces.isEmpty()) return ""
            val stress = traces.filter { it.kind == "stress_test" }
            if (stress.isNotEmpty()) {
                return "Menyiapkan hasil ${stress.first().label.take(36)}..."
            }
            val kroniks = traces.filter { it.kind == "kronik" }
            if (kroniks.isNotEmpty()) {
                val labels = kroniks.take(2).joinToString(", ") { "\"${it.label.take(30)}\"" }
                return "Membaca Kronik: $labels..."
            }
            val skills = traces.filter { it.kind == "skill" }
            val refs = traces.filter { it.kind == "ref" }
            if (skills.isNotEmpty() || refs.isNotEmpty()) {
                val parts = buildList {
                    skills.take(1).forEach { add(it.label.take(28)) }
                    refs.take(2).forEach { add(it.label.take(28)) }
                }
                return "Membaca skill & ref: ${parts.joinToString(", ")}..."
            }
            val urls = traces.filter { it.kind == "url" }
            if (urls.isNotEmpty()) {
                return "Membaca halaman: ${urls.first().label.take(34)}..."
            }
            val docs = traces.filter { it.kind == "doc" }
            if (docs.isNotEmpty()) {
                return "Membaca dokumen: ${docs.first().label.take(34)}..."
            }
            val ideku = traces.filter { it.kind == "ideku" }
            if (ideku.isNotEmpty()) {
                return "Membaca IdeKu: \"${ideku.first().label.take(32)}\"..."
            }
            val cuci = traces.filter { it.kind == "cuci" }
            if (cuci.isNotEmpty()) {
                return "Membaca ${cuci.first().label}..."
            }
            val daily = traces.filter { it.kind == "dailyos" }
            if (daily.isNotEmpty()) {
                return "Membaca Daily OS: ${daily.first().label.take(32)}..."
            }
            val linkku = traces.filter { it.kind == "linkku" }
            if (linkku.isNotEmpty()) {
                return "Membaca LinkKu: ${linkku.first().label.take(32)}..."
            }
            return ""
        }
    }
}
