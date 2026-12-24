package com.ecosystemku.assistant.ui.assist

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ecosystemku.assistant.data.audio.AmbientPlaybackController
import com.ecosystemku.assistant.data.audio.BookPlayResolution
import com.ecosystemku.assistant.data.audio.ListeningPlaybackActions
import com.ecosystemku.assistant.data.audio.MusicQueryResolution
import com.ecosystemku.assistant.data.audio.RemMediaControllerHost
import com.ecosystemku.assistant.data.audio.TtsAudioManager
import com.ecosystemku.assistant.data.audio.TtsEngineMode
import com.ecosystemku.assistant.data.kg.BehavioralSignalSync
import com.ecosystemku.assistant.data.kg.KnowledgeGraphRepository
import com.ecosystemku.assistant.data.local.ApiKeyStore
import com.ecosystemku.assistant.data.local.AssistantDatabase
import com.ecosystemku.assistant.data.local.ChatAttachmentStorage
import com.ecosystemku.assistant.data.local.ChatAttachmentsCodec
import com.ecosystemku.assistant.data.local.ChatChoicesCodec
import com.ecosystemku.assistant.data.local.ChatMessageEntity
import com.ecosystemku.assistant.data.local.ContentProfileEntity
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciBookEntity
import com.ecosystemku.assistant.data.local.CuciCategoryEntity
import com.ecosystemku.assistant.data.local.CuciMemberEntity
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuUiState
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuUiState
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuUiState
import com.ecosystemku.assistant.data.network.ChatSseClient
import com.ecosystemku.assistant.data.network.LinkkuMetaClient
import com.ecosystemku.assistant.data.network.MaxTokensPreset
import com.ecosystemku.assistant.data.network.MemoryClient
import com.ecosystemku.assistant.data.network.MemoryProfileData
import com.ecosystemku.assistant.data.network.ReasoningEffortPreset
import com.ecosystemku.assistant.data.network.ToolCallMode
import com.ecosystemku.assistant.data.skills.RemSkillRegistry
import com.ecosystemku.assistant.data.skills.SkillFileStore
import com.ecosystemku.assistant.data.skills.SkillReferenceRetriever
import com.ecosystemku.assistant.device.DeviceActionEvent
import com.ecosystemku.assistant.domain.asisten.AsistenPipelineFactory
import com.ecosystemku.assistant.domain.asisten.ListeningCommandHelper
import com.ecosystemku.assistant.domain.asisten.LocalArchiveSearchEngine
import com.ecosystemku.assistant.domain.asisten.OrchestratorSnapshot
import com.ecosystemku.assistant.domain.asisten.OrchestratorUiCallbacks
import com.ecosystemku.assistant.domain.asisten.RemActionDispatcher
import com.ecosystemku.assistant.domain.asisten.RemChatOrchestrator
import com.ecosystemku.assistant.domain.asisten.RemPromptBuilder
import com.ecosystemku.assistant.domain.asisten.RemSessionStore
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString

data class AssistOverlayUiState(
    val profileName: String = "Mahfud",
    val themeMode: String = "dark",
    val isMuted: Boolean = false,
    val isVoiceClipMuted: Boolean = false,
    val voiceAutoSendEnabled: Boolean = false,
    val autoLearnMemory: Boolean = true,
    val kgMicroQuestionsEnabled: Boolean = true,
    val skillsEnabled: Boolean = true,
    val deviceLocationOptIn: Boolean = false,
    val toolCallMode: ToolCallMode = ToolCallMode.AUTO,
    val maxTokensPreset: MaxTokensPreset = MaxTokensPreset.NORMAL,
    val reasoningEffortPreset: ReasoningEffortPreset = ReasoningEffortPreset.AUTO,
    val ttsEngineMode: TtsEngineMode = TtsEngineMode.AUTO,
    val memoryProfile: MemoryProfileData = MemoryProfileData(),
    val currentSessionId: Long = 0L,
    val sessionMessages: List<ChatMessageEntity> = emptyList(),
    val overlayStartUserMsgId: Long? = null,
    val showRecentPreview: Boolean = false,
    val pendingAttachments: List<String> = emptyList(),
    val requestDocumentPickerForListening: Boolean = false,
    val isThinking: Boolean = false,
    val isSpeaking: Boolean = false,
    val isLearningMemory: Boolean = false,
    val pendingOpenApp: String? = null,
    val errorMessage: String? = null,
    val bannerMessage: String? = null,
    val totalKronikCount: Int = 0,
    val cuciMoneyState: CuciMoneyUiState = CuciMoneyUiState(),
    val linkkuState: LinkkuUiState = LinkkuUiState(),
    val idekuState: IdekuUiState = IdekuUiState(),
    val dailyOsState: DailyOsUiState = DailyOsUiState(),
    val kontenKuState: KontenKuUiState = KontenKuUiState()
)

@OptIn(ExperimentalCoroutinesApi::class)
class AssistOverlayViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AssistantDatabase.getInstance(application)
    private val chatDao = db.chatDao()
    private val userMemoryDao = db.userMemoryDao()
    private val kronikDao = db.kronikDao()
    private val linkkuDao = db.linkkuDao()
    private val cuciMoneyDao = db.cuciMoneyDao()
    private val idekuDao = db.idekuDao()
    private val dailyOsDao = db.dailyOsDao()
    private val kontenKuDao = db.kontenKuDao()
    private val remReminderDao = db.remReminderDao()
    private val kgDao = db.knowledgeGraphDao()
    private val skillDao = db.skillDao()
    private val asistenPrefs = application.getSharedPreferences("asisten_prefs", Context.MODE_PRIVATE)

    private val sseClient = ChatSseClient()
    private val audioManager = TtsAudioManager(application, sseClient.httpClient)

    private val _uiState = MutableStateFlow(AssistOverlayUiState())
    val uiState: StateFlow<AssistOverlayUiState> = _uiState.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _thinkingStatus = MutableStateFlow("")
    val thinkingStatus: StateFlow<String> = _thinkingStatus.asStateFlow()

    private val _deviceEvents = MutableSharedFlow<DeviceActionEvent>(extraBufferCapacity = 8)
    val deviceEvents: SharedFlow<DeviceActionEvent> = _deviceEvents.asSharedFlow()

    private val _activeSessionId = MutableStateFlow(0L)
    private var streamJob: Job? = null
    private var memoryProfileJob: Job? = null
    private var pendingListeningAfterUpload: Boolean = false

    private val pipeline = AsistenPipelineFactory.create(
        appContext = application,
        scope = viewModelScope,
        sseClient = sseClient,
        audioManager = audioManager,
        callbacks = object : OrchestratorUiCallbacks {
            override fun getSnapshot(): OrchestratorSnapshot {
                val st = _uiState.value
                return OrchestratorSnapshot(
                    profileName = st.profileName,
                    memoryProfile = st.memoryProfile,
                    isMuted = st.isMuted,
                    autoLearnMemory = st.autoLearnMemory,
                    kgMicroQuestionsEnabled = st.kgMicroQuestionsEnabled,
                    skillsEnabled = st.skillsEnabled,
                    currentExpression = "none",
                    totalKronikCount = st.totalKronikCount,
                    cuciMoneyState = st.cuciMoneyState,
                    linkkuState = st.linkkuState,
                    idekuState = st.idekuState,
                    dailyOsState = st.dailyOsState,
                    kontenKuState = st.kontenKuState,
                    deviceLocationOptIn = st.deviceLocationOptIn,
                    toolCallMode = st.toolCallMode,
                    maxTokens = st.maxTokensPreset.tokens,
                    reasoningEffort = st.reasoningEffortPreset,
                    ttsEngineMode = st.ttsEngineMode,
                    isStageHidden = true,
                    suppressChatAudio = false,
                    isTemporaryChat = false
                )
            }

            override fun setThinking(thinking: Boolean) {
                _uiState.update { it.copy(isThinking = thinking) }
            }

            override fun setThinkingStatus(status: String) {
                _thinkingStatus.value = status
            }

            override fun setStreamingText(text: String) {
                _streamingText.value = text
            }

            override fun setErrorMessage(message: String?) {
                _uiState.update { it.copy(errorMessage = message) }
            }

            override fun setPendingOpenApp(app: String?) {
                _uiState.update { it.copy(pendingOpenApp = app) }
            }

            override fun setLearningMemory(learning: Boolean) {
                _uiState.update { it.copy(isLearningMemory = learning) }
            }

            override fun applyExpression(name: String, autoRevert: Boolean) = Unit

            override fun showBanner(message: String) {
                showBannerMessage(message)
            }

            override fun onMemoryMutated(forceRefresh: Boolean) {
                refreshMemoryProfile(force = forceRefresh)
            }

            override fun onDevicePermissionNeeded(event: DeviceActionEvent.RequestPermission) {
                _deviceEvents.tryEmit(event)
            }

            override fun onTemporaryAssistantMessage(message: ChatMessageEntity) = Unit

            override fun resetIdleTimer() = Unit

            override fun hideIdleBubble() = Unit
        },
        onDeviceEvent = { event -> _deviceEvents.tryEmit(event) }
    )
    private val cuciPrefs = pipeline.cuciPrefs
    private val kgRepository = pipeline.kgRepository
    private val skillRegistry = pipeline.skillRegistry
    private val memoryClient = pipeline.memoryClient
    private val chatOrchestrator = pipeline.orchestrator

    init {
        ApiKeyStore.init(application)
        RemMediaControllerHost.registerChatAudioManager(audioManager)
        audioManager.onTtsError = { msg -> showBannerMessage(TtsAudioManager.formatErrorBanner(msg)) }
        reloadPrefs()
        startObservers()
    }

    fun reloadPrefs() {
        val profileName = asistenPrefs.getString("asisten_profile_name", "Mahfud")
            ?.trim()
            ?.ifBlank { "Mahfud" }
            ?: "Mahfud"
        val muted = asistenPrefs.getBoolean("asisten_muted", false)
        val clipMuted = asistenPrefs.getBoolean("asisten_voice_clip_muted", false)
        val themeMode = asistenPrefs.getString("asisten_theme_mode", "dark") ?: "dark"
        val autoLearn = asistenPrefs.getBoolean("asisten_auto_learn", true)
        val kgMicro = asistenPrefs.getBoolean("asisten_kg_micro_questions", true)
        val skillsOn = asistenPrefs.getBoolean("asisten_skills_enabled", true)
        val locOptIn = asistenPrefs.getBoolean("asisten_device_location_opt_in", false)
        val voiceAutoSend = asistenPrefs.getBoolean("asisten_voice_auto_send", false)
        val toolMode = ToolCallMode.fromKey(asistenPrefs.getString("asisten_tool_call_mode", ToolCallMode.AUTO.key))
        val maxTok = MaxTokensPreset.fromTokens(asistenPrefs.getInt("asisten_max_tokens_preset", MaxTokensPreset.NORMAL.tokens))
        val reasoningEffort = ReasoningEffortPreset.fromKey(
            asistenPrefs.getString("asisten_reasoning_effort_preset", ReasoningEffortPreset.AUTO.key)
        )
        val ttsMode = TtsEngineMode.fromKey(asistenPrefs.getString("asisten_tts_engine_mode", TtsEngineMode.AUTO.key))
        val rawMemProfile = asistenPrefs.getString("asisten_memory_profile_json", null)
        val memProfile = if (!rawMemProfile.isNullOrBlank()) {
            runCatching { DailyOsHelpers.json.decodeFromString<MemoryProfileData>(rawMemProfile) }
                .getOrDefault(MemoryProfileData())
        } else {
            MemoryProfileData()
        }
        val bookId = cuciPrefs.getLong("cm_book_id", 1L)
        val lastAccRaw = cuciPrefs.getString("cm_last_acc", "{}").orEmpty()
        val lastAccMap = runCatching {
            CuciMoneyHelpers.json.decodeFromString<Map<Long, Long>>(lastAccRaw)
        }.getOrDefault(emptyMap())

        audioManager.setTtsMuted(muted)
        audioManager.setClipMuted(clipMuted)
        audioManager.setEngineMode(ttsMode)
        audioManager.prewarmLocalPiperIfReady()
        // Overlay tidak punya Live2D stage, namun audio tetap aktif mengikuti setelan Mute.
        audioManager.setChatAudioSuppressed(false)

        _uiState.update { state ->
            state.copy(
                profileName = profileName,
                themeMode = themeMode,
                isMuted = muted,
                isVoiceClipMuted = clipMuted,
                voiceAutoSendEnabled = voiceAutoSend,
                autoLearnMemory = autoLearn,
                kgMicroQuestionsEnabled = kgMicro,
                skillsEnabled = skillsOn,
                deviceLocationOptIn = locOptIn,
                toolCallMode = toolMode,
                maxTokensPreset = maxTok,
                reasoningEffortPreset = reasoningEffort,
                ttsEngineMode = ttsMode,
                memoryProfile = memProfile,
                cuciMoneyState = state.cuciMoneyState.copy(
                    currentBookId = bookId,
                    lastAccByBook = lastAccMap
                )
            )
        }
        if (!_uiState.value.isThinking && _activeSessionId.value > 0L) {
            viewModelScope.launch {
                val resolved = RemSessionStore.resolveOrCreateActiveSessionId(
                    asistenPrefs = asistenPrefs,
                    chatDao = chatDao,
                    profileName = profileName
                )
                if (resolved != _activeSessionId.value) {
                    _activeSessionId.value = resolved
                    _uiState.update { it.copy(currentSessionId = resolved) }
                }
            }
        }
    }

    private fun startObservers() {
        viewModelScope.launch {
            val activeId = RemSessionStore.resolveOrCreateActiveSessionId(
                asistenPrefs = asistenPrefs,
                chatDao = chatDao,
                profileName = _uiState.value.profileName
            )
            _activeSessionId.value = activeId
            _uiState.update { it.copy(currentSessionId = activeId) }

            launch {
                _activeSessionId.flatMapLatest { sid ->
                    if (sid <= 0L) flowOf(emptyList())
                    else chatDao.observeRecentBySession(sid, 40)
                }.collect { msgs ->
                    _uiState.update { it.copy(sessionMessages = msgs) }
                }
            }
        }

        viewModelScope.launch {
            audioManager.isSpeaking.collect { speaking ->
                _uiState.update { it.copy(isSpeaking = speaking) }
                AmbientPlaybackController.getInstance(getApplication()).setSpeaking(speaking)
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            skillRegistry.ensureBuiltinsSeeded()
            skillRegistry.syncInternalFilesToDb()
        }

        viewModelScope.launch {
            kronikDao.observeVisibleEntries().collect { list ->
                _uiState.update { it.copy(totalKronikCount = list.size) }
            }
        }

        viewModelScope.launch {
            combine(
                linkkuDao.observeAllLinks(),
                linkkuDao.observeCategories()
            ) { links, cats -> links to cats }
                .collect { (links, cats) ->
                    _uiState.update { st ->
                        st.copy(linkkuState = st.linkkuState.copy(links = links, categories = cats))
                    }
                }
        }

        viewModelScope.launch {
            val primaryFlow = combine(
                cuciMoneyDao.observeBooks(),
                cuciMoneyDao.observeAccounts(),
                cuciMoneyDao.observeCategories(),
                cuciMoneyDao.observeMembers()
            ) { books, accounts, categories, members ->
                listOf(books, accounts, categories, members)
            }
            val secondaryFlow = combine(
                cuciMoneyDao.observeTransactions(),
                cuciMoneyDao.observeMasterBudgets(),
                cuciMoneyDao.observeWishlists()
            ) { trxs, budgets, wishlists ->
                Triple(trxs, budgets, wishlists)
            }
            combine(primaryFlow, secondaryFlow) { p, s -> p to s }
                .collect { (p, s) ->
                    @Suppress("UNCHECKED_CAST")
                    val books = p[0] as List<CuciBookEntity>
                    @Suppress("UNCHECKED_CAST")
                    val accounts = p[1] as List<CuciAccountEntity>
                    @Suppress("UNCHECKED_CAST")
                    val categories = p[2] as List<CuciCategoryEntity>
                    @Suppress("UNCHECKED_CAST")
                    val members = p[3] as List<CuciMemberEntity>
                    _uiState.update { st ->
                        val activeBookId = if (books.any { it.id == st.cuciMoneyState.currentBookId }) {
                            st.cuciMoneyState.currentBookId
                        } else {
                            books.firstOrNull()?.id ?: 1L
                        }
                        st.copy(
                            cuciMoneyState = st.cuciMoneyState.copy(
                                books = books,
                                accounts = accounts,
                                categories = categories,
                                members = members,
                                transactions = s.first,
                                masterBudgets = s.second,
                                wishlists = s.third,
                                currentBookId = activeBookId
                            ),
                            idekuState = st.idekuState.copy(wishlists = s.third)
                        )
                    }
                }
        }

        viewModelScope.launch {
            idekuDao.observeAll().collect { items ->
                _uiState.update { st -> st.copy(idekuState = st.idekuState.copy(ideas = items)) }
            }
        }

        viewModelScope.launch {
            combine(
                dailyOsDao.observeHabits(),
                dailyOsDao.observeTodos()
            ) { habits, todos -> habits to todos }
                .collect { (habits, todos) ->
                    _uiState.update { st ->
                        st.copy(dailyOsState = st.dailyOsState.copy(habits = habits, todos = todos))
                    }
                }
        }

        viewModelScope.launch {
            combine(
                kontenKuDao.observeProfile(),
                kontenKuDao.observeItems(),
                kontenKuDao.observeHooks()
            ) { profile, items, hooks ->
                Triple(profile ?: ContentProfileEntity(), items, hooks)
            }.collect { (profile, items, hooks) ->
                _uiState.update { st ->
                    st.copy(
                        kontenKuState = KontenKuUiState(
                            profile = profile,
                            items = items,
                            hooks = hooks
                        )
                    )
                }
            }
        }
    }

    private fun refreshMemoryProfile(force: Boolean = false) {
        memoryProfileJob?.cancel()
        memoryProfileJob = viewModelScope.launch {
            if (!force && _uiState.value.memoryProfile.manuallyEdited) return@launch
            val allMemories = userMemoryDao.getActiveMemories()
            val allSummaries = userMemoryDao.getLatestSummaries(3)
            if (allMemories.isEmpty() && allSummaries.isEmpty()) return@launch
            if (!ApiKeyStore.isLlmConfigured(getApplication())) return@launch
            val res = memoryClient.synthesizeProfileSummaryResult(allMemories, allSummaries)
            res.onSuccess { synthesized ->
                val encoded = DailyOsHelpers.json.encodeToString(synthesized)
                asistenPrefs.edit().putString("asisten_memory_profile_json", encoded).apply()
                _uiState.update { it.copy(memoryProfile = synthesized) }
            }
        }
    }

    fun onInputChanged(value: String) {
        _inputText.value = value
    }

    fun toggleVoiceAutoSend(enabled: Boolean) {
        asistenPrefs.edit().putBoolean("asisten_voice_auto_send", enabled).apply()
        _uiState.update { it.copy(voiceAutoSendEnabled = enabled) }
    }

    fun toggleRecentPreview() {
        _uiState.update {
            if (it.overlayStartUserMsgId != null) {
                it.copy(
                    overlayStartUserMsgId = null,
                    showRecentPreview = true
                )
            } else {
                it.copy(showRecentPreview = !it.showRecentPreview)
            }
        }
    }

    fun collapseResponseCard() {
        _uiState.update {
            it.copy(
                overlayStartUserMsgId = null,
                showRecentPreview = false,
                errorMessage = null,
                bannerMessage = null
            )
        }
    }

    fun showBannerMessage(message: String) {
        _uiState.update { it.copy(bannerMessage = message) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun consumeOpenApp() {
        _uiState.update { it.copy(pendingOpenApp = null) }
    }

    fun setReasoningEffortPreset(preset: ReasoningEffortPreset) {
        asistenPrefs.edit().putString("asisten_reasoning_effort_preset", preset.key).apply()
        _uiState.update { it.copy(reasoningEffortPreset = preset) }
    }

    fun addPendingImageUris(uris: List<Uri>) {
        if (uris.isEmpty() || _uiState.value.isThinking) return
        val remaining = ChatAttachmentStorage.remainingImageSlots(_uiState.value.pendingAttachments)
        if (remaining <= 0) {
            showBannerMessage("Maksimal ${ChatAttachmentStorage.MAX_ATTACHMENTS_PER_MESSAGE} gambar per pesan")
            return
        }
        val toProcess = uris.take(remaining)
        viewModelScope.launch {
            val saved = toProcess.mapNotNull { uri ->
                ChatAttachmentStorage.compressAndSaveFromUri(getApplication(), uri)
            }
            if (saved.isNotEmpty()) {
                _uiState.update { st ->
                    val merged = (st.pendingAttachments + saved).distinct()
                    st.copy(pendingAttachments = merged)
                }
            } else {
                showBannerMessage("Gagal memproses gambar")
            }
        }
    }

    fun addPendingDocumentUris(uris: List<Uri>) {
        if (uris.isEmpty() || _uiState.value.isThinking) return
        val remaining = ChatAttachmentStorage.remainingDocumentSlots(_uiState.value.pendingAttachments)
        if (remaining <= 0) {
            showBannerMessage("Maksimal ${ChatAttachmentStorage.MAX_DOCUMENTS_PER_MESSAGE} dokumen per pesan")
            return
        }
        val toProcess = uris.take(remaining)
        val skipped = uris.size > remaining
        viewModelScope.launch {
            val saved = mutableListOf<String>()
            var firstError: String? = null
            toProcess.forEach { uri ->
                when (val res = ChatAttachmentStorage.saveDocumentFromUri(getApplication(), uri)) {
                    is com.ecosystemku.assistant.data.local.DocumentSaveResult.Success -> saved.add(res.filename)
                    is com.ecosystemku.assistant.data.local.DocumentSaveResult.Error -> {
                        if (firstError == null) firstError = res.message
                    }
                }
            }
            if (saved.isNotEmpty()) {
                if (pendingListeningAfterUpload) {
                    pendingListeningAfterUpload = false
                    val commandText = _inputText.value.trim().ifBlank { ListeningCommandHelper.COMMAND_LISTENING_BOOK }
                    _inputText.value = ""
                    persistUserMessageWithoutLlm(commandText, saved)
                    startListeningBook(saved.first())
                } else {
                    _uiState.update { st ->
                        val merged = (st.pendingAttachments + saved).distinct()
                        st.copy(pendingAttachments = merged)
                    }
                }
            } else if (firstError != null) {
                pendingListeningAfterUpload = false
            }
            when {
                firstError != null -> showBannerMessage(firstError!!)
                skipped -> showBannerMessage("Maksimal ${ChatAttachmentStorage.MAX_DOCUMENTS_PER_MESSAGE} dokumen per pesan")
            }
        }
    }

    fun consumeListeningDocumentPickerRequest() {
        if (_uiState.value.requestDocumentPickerForListening) {
            _uiState.update { it.copy(requestDocumentPickerForListening = false) }
        }
    }

    fun cancelPendingListeningUpload() {
        pendingListeningAfterUpload = false
    }

    fun handleMediaControlCommand(command: String) {
        val statusMsg = RemMediaControllerHost.handleMediaControlCommand(command)
        showBannerMessage(statusMsg)
    }

    fun playLocalMusicByQuery(rawQuery: String) {
        val query = rawQuery.trim().ifBlank { "acak" }
        audioManager.stop()
        viewModelScope.launch {
            when (val res = ListeningPlaybackActions.resolveAndPlayMusicByQuery(getApplication(), query)) {
                MusicQueryResolution.NoLinkedFolder -> {
                    showBannerMessage("Pilih folder musik dulu di Rem → Asisten (@playmusic)")
                }
                is MusicQueryResolution.EmptyLibrary -> {
                    showBannerMessage("Belum ada file musik (MP3/FLAC/M4A/WAV/OGG) di folder \"${res.folderLabel}\".")
                }
                is MusicQueryResolution.NotFound -> {
                    showBannerMessage("Lagu \"$query\" belum ketemu di folder \"${res.folderLabel}\"")
                }
                is MusicQueryResolution.Played -> {
                    showBannerMessage("Memutar: ${res.source.title}")
                }
            }
        }
    }

    fun startListeningBook(filename: String) {
        if (filename.isBlank() || !ChatAttachmentStorage.isDocumentAttachment(filename)) return
        audioManager.stop()
        viewModelScope.launch {
            when (
                val res = ListeningPlaybackActions.resolveAndPlayDocument(
                    context = getApplication(),
                    filename = filename,
                    isPiperInstalled = audioManager.getLocalPiperStatus().isInstalled
                )
            ) {
                BookPlayResolution.PiperNotInstalled -> {
                    _uiState.update {
                        it.copy(
                            errorMessage = "Model Piper lokal belum terpasang. Pasang di Setelan → AI & Suara untuk mendengarkan gratis offline."
                        )
                    }
                }
                BookPlayResolution.UnreadableDocument -> {
                    showBannerMessage("Dokumen tidak dapat dibaca untuk didengarkan")
                }
                is BookPlayResolution.Played -> {
                    showBannerMessage("Membacakan: ${res.displayName}")
                }
            }
        }
    }

    private fun handlePlayMusicCommand(text: String, isFromInput: Boolean) {
        if (isFromInput) {
            _inputText.value = ""
        }
        val query = ListeningCommandHelper.extractPlayMusicQuery(text)
        playLocalMusicByQuery(query)
    }

    private fun handleListeningBookCommand(
        text: String,
        attachments: List<String>,
        isFromInput: Boolean
    ) {
        if (!audioManager.getLocalPiperStatus().isInstalled) {
            _uiState.update {
                it.copy(
                    errorMessage = "Model Piper lokal belum terpasang. Pasang di Setelan → AI & Suara untuk mendengarkan gratis offline."
                )
            }
            return
        }
        val pendingDoc = ListeningCommandHelper.resolveBookDocumentTarget(attachments, emptyList())
        if (pendingDoc != null) {
            if (isFromInput) {
                _inputText.value = ""
                _uiState.update { it.copy(pendingAttachments = emptyList()) }
            }
            viewModelScope.launch {
                persistUserMessageWithoutLlm(
                    text = text.ifBlank { ListeningCommandHelper.COMMAND_LISTENING_BOOK },
                    attachments = attachments
                )
                startListeningBook(pendingDoc)
            }
            return
        }

        val sessionAttachmentsReversed = _uiState.value.sessionMessages
            .asReversed()
            .flatMap { ChatAttachmentsCodec.decode(it.attachmentsJson).asReversed() }
        val latestSessionDoc = ListeningCommandHelper.resolveBookDocumentTarget(
            pendingAttachments = emptyList(),
            sessionAttachmentsReversed = sessionAttachmentsReversed
        )
        if (latestSessionDoc != null) {
            if (isFromInput) {
                _inputText.value = ""
            }
            startListeningBook(latestSessionDoc)
            return
        }

        pendingListeningAfterUpload = true
        _uiState.update { it.copy(requestDocumentPickerForListening = true) }
    }

    private suspend fun ensureActiveSessionId(): Long {
        var sid = _activeSessionId.value
        if (sid <= 0L || chatDao.getSessionById(sid) == null) {
            sid = RemSessionStore.createSessionWithGreeting(
                chatDao = chatDao,
                profileName = _uiState.value.profileName
            )
            asistenPrefs.edit().putLong(RemSessionStore.PREF_ACTIVE_SESSION_ID, sid).apply()
            _activeSessionId.value = sid
            _uiState.update { it.copy(currentSessionId = sid) }
        }
        return sid
    }

    private suspend fun persistUserMessageWithoutLlm(text: String, attachments: List<String>) {
        val nowTs = System.currentTimeMillis()
        val sid = ensureActiveSessionId()
        val userMsgId = chatDao.insert(
            ChatMessageEntity(
                sessionId = sid,
                role = "user",
                content = text,
                createdAt = nowTs,
                attachmentsJson = ChatAttachmentsCodec.encode(attachments)
            )
        )
        _uiState.update { st ->
            st.copy(
                overlayStartUserMsgId = st.overlayStartUserMsgId ?: userMsgId,
                showRecentPreview = false
            )
        }
        val session = chatDao.getSessionById(sid)
        if (session != null && session.title == "Obrolan Baru") {
            val autoTitle = if (attachments.isNotEmpty()) {
                ChatAttachmentStorage.autoTitleForAttachments(attachments)
            } else {
                "Bacaan Rem"
            }
            chatDao.updateSession(sid, autoTitle, nowTs)
        } else {
            chatDao.touchSession(sid, nowTs)
        }
    }

    fun removePendingAttachment(filename: String) {
        if (_uiState.value.isThinking) return
        _uiState.update { st ->
            st.copy(pendingAttachments = st.pendingAttachments.filterNot { it == filename })
        }
        viewModelScope.launch(Dispatchers.IO) {
            val referenced = chatDao.getAllAttachmentsJson()
                .flatMap { ChatAttachmentsCodec.decode(it) }
                .toSet()
            if (filename !in referenced) {
                ChatAttachmentStorage.deleteFiles(getApplication(), listOf(filename))
            }
        }
    }

    fun resetOverlayTurnForFreshInvoke() {
        _uiState.update {
            it.copy(
                overlayStartUserMsgId = null,
                showRecentPreview = false,
                errorMessage = null,
                bannerMessage = null
            )
        }
    }

    fun stopAudio() {
        audioManager.stop()
    }

    fun startNewSession() {
        if (_uiState.value.isThinking) cancelGeneration()
        viewModelScope.launch {
            val curId = _activeSessionId.value
            if (curId > 0L && chatDao.countBySessionAndRole(curId, "user") == 0) {
                _uiState.update {
                    it.copy(
                        overlayStartUserMsgId = null,
                        showRecentPreview = false,
                        bannerMessage = "Sudah di obrolan baru"
                    )
                }
                return@launch
            }
            val newId = RemSessionStore.createSessionWithGreeting(
                chatDao = chatDao,
                profileName = _uiState.value.profileName
            )
            asistenPrefs.edit().putLong(RemSessionStore.PREF_ACTIVE_SESSION_ID, newId).apply()
            _activeSessionId.value = newId
            _uiState.update {
                it.copy(
                    currentSessionId = newId,
                    overlayStartUserMsgId = null,
                    showRecentPreview = false,
                    bannerMessage = "Obrolan baru siap, ${_uiState.value.profileName}"
                )
            }
        }
    }

    fun sendMessage() {
        sendMessageInternal(overrideText = null)
    }

    fun selectMessageChoices(messageId: Long, selectedItems: List<String>) {
        val cleaned = selectedItems.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty() || _uiState.value.isThinking) return
        val target = _uiState.value.sessionMessages.firstOrNull { it.id == messageId } ?: return
        val existingChoices = ChatChoicesCodec.decode(target.choicesJson) ?: return
        if (existingChoices.selected.isNotEmpty()) return
        val updatedChoices = existingChoices.copy(selected = cleaned)
        val encoded = ChatChoicesCodec.encode(updatedChoices)
        viewModelScope.launch {
            chatDao.updateChoicesJson(messageId, encoded)
            sendMessageInternal(overrideText = cleaned.joinToString(", "))
        }
    }

    private fun sendMessageInternal(overrideText: String?) {
        val isFromInput = overrideText == null
        val text = (overrideText ?: _inputText.value).trim()
        val attachments = if (isFromInput) _uiState.value.pendingAttachments else emptyList()
        if ((text.isEmpty() && attachments.isEmpty()) || _uiState.value.isThinking) return
        if (ListeningCommandHelper.isListeningBookCommand(text)) {
            handleListeningBookCommand(text = text, attachments = attachments, isFromInput = isFromInput)
            return
        }
        if (ListeningCommandHelper.isPlayMusicCommand(text)) {
            handlePlayMusicCommand(text = text, isFromInput = isFromInput)
            return
        }
        if (!ApiKeyStore.isLlmConfigured(getApplication())) {
            _uiState.update {
                it.copy(errorMessage = "LLM belum diatur. Buka Rem lalu isi Base URL, Model, & API Key di Setelan.")
            }
            return
        }

        if (isFromInput) {
            _inputText.value = ""
            if (attachments.isNotEmpty()) {
                _uiState.update { it.copy(pendingAttachments = emptyList()) }
            }
        }

        _thinkingStatus.value = "Menyusun konteks..."
        _streamingText.value = ""
        _uiState.update { it.copy(isThinking = true, errorMessage = null, bannerMessage = null) }

        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            try {
                val sid = ensureActiveSessionId()
                val nowTs = System.currentTimeMillis()
                val userMsgId = chatDao.insert(
                    ChatMessageEntity(
                        sessionId = sid,
                        role = "user",
                        content = text,
                        createdAt = nowTs,
                        attachmentsJson = ChatAttachmentsCodec.encode(attachments)
                    )
                )
                _uiState.update { st ->
                    st.copy(
                        overlayStartUserMsgId = st.overlayStartUserMsgId ?: userMsgId,
                        showRecentPreview = false
                    )
                }

                val session = chatDao.getSessionById(sid)
                if (session != null && session.title == "Obrolan Baru") {
                    val cleanTitle = text.replace('\n', ' ').trim()
                    val autoTitle = when {
                        cleanTitle.length > 42 -> cleanTitle.take(42) + "..."
                        cleanTitle.isNotBlank() -> cleanTitle
                        attachments.isNotEmpty() -> ChatAttachmentStorage.autoTitleForAttachments(attachments)
                        else -> "Obrolan"
                    }
                    chatDao.updateSession(sid, autoTitle, nowTs)
                } else {
                    chatDao.touchSession(sid, nowTs)
                }

                chatOrchestrator.streamReply(
                    sessionId = sid,
                    sourceUserMsgId = userMsgId,
                    isCallMode = false,
                    isTemporaryChat = false
                )
            } finally {
                if (streamJob == coroutineContext[Job] && _uiState.value.isThinking) {
                    _thinkingStatus.value = ""
                    _uiState.update { it.copy(isThinking = false) }
                }
            }
        }
    }

    fun cancelGeneration() {
        val job = streamJob
        if (job != null && job.isActive) {
            job.cancel()
        }
        streamJob = null
        audioManager.stop()
        _thinkingStatus.value = ""
        _streamingText.value = ""
        _uiState.update {
            it.copy(isThinking = false, isLearningMemory = false)
        }
    }

    fun stopAudioAndStream() {
        val job = streamJob
        if (job != null && job.isActive) {
            job.cancel()
        }
        streamJob = null
        audioManager.stop()
        _thinkingStatus.value = ""
        _streamingText.value = ""
        _uiState.update {
            it.copy(isThinking = false, isLearningMemory = false)
        }
    }

    fun executeAmbientCommand(query: String, durationMinutes: Int?) {
        val msg = AmbientPlaybackController.getInstance(getApplication()).executeCommand(query, durationMinutes)
        showBannerMessage(msg)
    }

    fun stopAmbientPlayback() {
        val msg = AmbientPlaybackController.getInstance(getApplication()).stopPlayback(showBanner = false)
        showBannerMessage(msg)
    }

    override fun onCleared() {
        super.onCleared()
        AmbientPlaybackController.getInstance(getApplication()).setSpeaking(false)
        audioManager.release()
    }
}
