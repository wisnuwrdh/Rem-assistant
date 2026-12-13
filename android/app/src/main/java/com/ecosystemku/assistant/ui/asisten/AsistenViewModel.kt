package com.ecosystemku.assistant.ui.asisten

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ecosystemku.assistant.assist.AssistTriggerAction
import com.ecosystemku.assistant.call.RemCallCoordinator
import com.ecosystemku.assistant.call.RemCallSessionState
import com.ecosystemku.assistant.call.TemporaryCallDelegate
import com.ecosystemku.assistant.data.audio.BluetoothCallAudioMode
import com.ecosystemku.assistant.data.audio.CallAudioRoute
import com.ecosystemku.assistant.data.audio.LocalPiperModelStatus
import com.ecosystemku.assistant.data.audio.TtsAudioManager
import com.ecosystemku.assistant.data.audio.TtsEngineMode
import com.ecosystemku.assistant.data.audio.TtsLanguagePreset
import com.ecosystemku.assistant.data.audio.TtsProviderId
import com.ecosystemku.assistant.data.local.TtsFieldKind
import com.ecosystemku.assistant.data.backup.EcosystemBackupRepository
import com.ecosystemku.assistant.data.backup.EcosystemZipImportResult
import com.ecosystemku.assistant.data.cloud.CloudAuthResult
import com.ecosystemku.assistant.data.cloud.CloudBackupCrypto
import com.ecosystemku.assistant.data.cloud.CloudBackupPrefsKeys
import com.ecosystemku.assistant.data.cloud.CloudBackupScheduler
import com.ecosystemku.assistant.data.cloud.CloudBackupUiState
import com.ecosystemku.assistant.data.cloud.CloudRestoreFetchResult
import com.ecosystemku.assistant.data.cloud.CloudSyncResult
import com.ecosystemku.assistant.data.cloud.GoogleDriveBackupClient
import com.ecosystemku.assistant.data.kg.BehavioralSignalSync
import com.ecosystemku.assistant.data.kg.KnowledgeGraphHelpers
import com.ecosystemku.assistant.data.kg.KnowledgeGraphRepository
import com.ecosystemku.assistant.data.kg.SimilarityBenchmark
import com.ecosystemku.assistant.data.kg.SimilarityRunReport
import com.ecosystemku.assistant.data.skills.ExternalSkillSyncManager
import com.ecosystemku.assistant.data.skills.MarkdownImportCandidate
import com.ecosystemku.assistant.data.skills.RemSkillRegistry
import com.ecosystemku.assistant.data.skills.RemSkillSelector
import com.ecosystemku.assistant.data.skills.SkillFileStore
import com.ecosystemku.assistant.data.skills.SkillMarkdownParser
import com.ecosystemku.assistant.data.skills.SkillReferenceFileUiItem
import com.ecosystemku.assistant.data.skills.SkillReferenceRetriever
import com.ecosystemku.assistant.data.skills.SkillUiItem
import com.ecosystemku.assistant.data.local.AiConfigField
import com.ecosystemku.assistant.data.local.AiConfigSnapshot
import com.ecosystemku.assistant.data.local.ApiKeyStore
import com.ecosystemku.assistant.data.local.AssistantDatabase
import com.ecosystemku.assistant.data.local.SkillJsonListCodec
import com.ecosystemku.assistant.data.local.SkillReferenceOrigin
import com.ecosystemku.assistant.data.local.SkillSourceType
import com.ecosystemku.assistant.data.local.ChatAttachmentStorage
import com.ecosystemku.assistant.data.local.ChatAttachmentsCodec
import com.ecosystemku.assistant.data.local.ChatChoicesCodec
import com.ecosystemku.assistant.data.local.ChatMessageEntity
import com.ecosystemku.assistant.data.local.ChatSessionEntity
import com.ecosystemku.assistant.data.local.ContentHookEntity
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.local.ContentProfileEntity
import com.ecosystemku.assistant.data.local.ConversationSummaryEntity
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciBookEntity
import com.ecosystemku.assistant.data.local.CuciCategoryEntity
import com.ecosystemku.assistant.data.local.CuciMasterBudgetEntity
import com.ecosystemku.assistant.data.local.CuciMemberEntity
import com.ecosystemku.assistant.data.local.CuciSavingsHistoryDto
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import com.ecosystemku.assistant.data.local.CuciWishlistEntity
import com.ecosystemku.assistant.data.local.DailyOsHabitEntity
import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import com.ecosystemku.assistant.data.local.IdekuIdeaEntity
import com.ecosystemku.assistant.data.local.KgEdgeEntity
import com.ecosystemku.assistant.data.local.KgNodeEntity
import com.ecosystemku.assistant.data.local.KronikEntryEntity
import com.ecosystemku.assistant.data.local.LinkkuBackupWrapperDto
import com.ecosystemku.assistant.data.local.LinkkuCategoryEntity
import com.ecosystemku.assistant.data.local.LinkkuEncryptedPrivatePayloadDto
import com.ecosystemku.assistant.data.local.LinkkuLinkEntity
import com.ecosystemku.assistant.data.local.RemReminderEntity
import com.ecosystemku.assistant.data.local.UserMemoryEntity
import com.ecosystemku.assistant.data.network.ChatSseClient
import com.ecosystemku.assistant.data.network.ChatStreamEvent
import com.ecosystemku.assistant.data.network.ChatTurnDto
import com.ecosystemku.assistant.data.network.DailyOsAiClient
import com.ecosystemku.assistant.data.network.DailyOsAiResult
import com.ecosystemku.assistant.data.network.DailyOsCoachMemoryDto
import com.ecosystemku.assistant.data.network.DailyOsIdekuIdeaDto
import com.ecosystemku.assistant.data.network.ExistingFactDto
import com.ecosystemku.assistant.data.network.ExistingKgNodeDto
import com.ecosystemku.assistant.data.network.HookVariationOption
import com.ecosystemku.assistant.data.network.IdekuAiClient
import com.ecosystemku.assistant.data.network.KontenKuAiClient
import com.ecosystemku.assistant.data.network.KronikMoodClient
import com.ecosystemku.assistant.data.network.LinkkuMetaClient
import com.ecosystemku.assistant.data.network.MemoryClient
import com.ecosystemku.assistant.data.network.MemoryNoiseFilter
import com.ecosystemku.assistant.data.network.MemoryProfileData
import com.ecosystemku.assistant.data.network.MemoryProfileSectionDto
import com.ecosystemku.assistant.data.network.MaxTokensPreset
import com.ecosystemku.assistant.data.network.PlannedScheduleSuggestion
import com.ecosystemku.assistant.data.network.RepurposeDraftResult
import com.ecosystemku.assistant.data.network.SseTagParser
import com.ecosystemku.assistant.data.network.ToolCallMode
import com.ecosystemku.assistant.device.AndroidDeviceBridge
import com.ecosystemku.assistant.device.DeviceActionEvent
import com.ecosystemku.assistant.domain.asisten.ActionWishlistCallbacks
import com.ecosystemku.assistant.domain.asisten.LocalArchiveSearchEngine
import com.ecosystemku.assistant.domain.asisten.OrchestratorSnapshot
import com.ecosystemku.assistant.domain.asisten.OrchestratorUiCallbacks
import com.ecosystemku.assistant.domain.asisten.RemActionDispatcher
import com.ecosystemku.assistant.domain.asisten.RemChatOrchestrator
import com.ecosystemku.assistant.domain.asisten.RemPromptBuilder
import com.ecosystemku.assistant.domain.asisten.RemSessionStore
import com.ecosystemku.assistant.live2d.Live2DStageCallbacks
import com.ecosystemku.assistant.live2d.WebViewLive2DStageController
import com.ecosystemku.assistant.notifications.DailyOsNotificationHelper
import com.ecosystemku.assistant.notifications.ProactiveCategory
import com.ecosystemku.assistant.notifications.ProactiveCheckRunner
import com.ecosystemku.assistant.notifications.ProactiveCheckScheduler
import com.ecosystemku.assistant.notifications.ProactivePrefsKeys
import com.ecosystemku.assistant.notifications.ProactiveRunResult
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyActions
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsActions
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHistoryLog
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsTodoSubtask
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuActions
import com.ecosystemku.assistant.ui.apps.ideku.IdekuHelpers
import com.ecosystemku.assistant.ui.apps.ideku.IdekuUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuViewMode
import com.ecosystemku.assistant.ui.apps.kontenku.ContentCtaTemplateDto
import com.ecosystemku.assistant.ui.apps.kontenku.ContentFunnel
import com.ecosystemku.assistant.ui.apps.kontenku.ContentPersonaDto
import com.ecosystemku.assistant.ui.apps.kontenku.ContentReviewEntryDto
import com.ecosystemku.assistant.ui.apps.kontenku.ContentStage
import com.ecosystemku.assistant.ui.apps.kontenku.HookPattern
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuActions
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuHelpers
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuUiState
import com.ecosystemku.assistant.ui.apps.kronik.KronikActions
import com.ecosystemku.assistant.ui.apps.kronik.KronikHelpers
import com.ecosystemku.assistant.ui.apps.kronik.KronikMood
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuActions
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuCrypto
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuHelpers
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuHelpers.toEntity
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuImportResult
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuUiState
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

sealed interface StageDragOutcome {
    data object HideStage : StageDragOutcome
    data class Resize(val clampedFraction: Float) : StageDragOutcome
}

object AsistenSessionModeHelpers {
    const val AUTO_HIDE_THRESHOLD = 0.22f
    const val MIN_STAGE_FRACTION = 0.35f
    const val MAX_STAGE_FRACTION = 0.70f

    fun computeStageDragOutcome(currentFraction: Float, deltaFraction: Float): StageDragOutcome {
        val rawNext = currentFraction + deltaFraction
        return if (rawNext < AUTO_HIDE_THRESHOLD) {
            StageDragOutcome.HideStage
        } else {
            StageDragOutcome.Resize(rawNext.coerceIn(MIN_STAGE_FRACTION, MAX_STAGE_FRACTION))
        }
    }

    fun buildTemporaryGreetingMessage(id: Long = -1L): ChatMessageEntity =
        ChatMessageEntity(
            id = id,
            sessionId = 0L,
            role = "assistant",
            content = "Mode Obrolan Temporary aktif (Read-Only). Riwayat obrolan & memori tidak akan disimpan, Tuan."
        )
}

data class AsistenUiState(
    val profileName: String = "Mahfud",
    val isMuted: Boolean = false,
    val isVoiceClipMuted: Boolean = false,
    val lastBackupLabel: String = "Belum pernah",
    val cloudState: CloudBackupUiState = CloudBackupUiState(),
    val themeMode: String = "dark", // "system" | "light" | "dark"
    val remCostume: String = "maid", // "maid" | "swimsuit"
    val aiConfig: AiConfigSnapshot = AiConfigSnapshot(),
    val apiConnectionOk: Boolean = false,
    val apiConnectionLabel: String = "LLM belum diatur",
    val isTestingApi: Boolean = false,
    val notifHabitEnabled: Boolean = true,
    val notifTodoEnabled: Boolean = true,
    val proactiveNotifEnabled: Boolean = true,
    val proactiveFinanceEnabled: Boolean = true,
    val proactiveHabitsEnabled: Boolean = true,
    val proactiveReflectionEnabled: Boolean = true,
    val proactiveIdeasEnabled: Boolean = true,
    val proactiveCalendarEnabled: Boolean = true,
    val proactiveQuietStart: String = "22:00",
    val proactiveQuietEnd: String = "07:00",
    val chatSessions: List<ChatSessionEntity> = emptyList(),
    val currentSessionId: Long = 0L,
    val isTemporaryChat: Boolean = false,
    val temporaryActiveSkillIds: List<String> = emptyList(),
    val messages: List<ChatMessageEntity> = emptyList(),
    val isThinking: Boolean = false,
    val isSpeaking: Boolean = false,
    val isModelReady: Boolean = false,
    val modelError: String? = null,
    val stageGeneration: Int = 0,
    val stageWallpaperFile: String? = null,
    val stageWallpaperDim: Float = 0.35f,
    val currentExpression: String = "none",
    val stageFraction: Float = 0.56f,
    val isStageHidden: Boolean = false,
    val isChatOpen: Boolean = true,
    val memories: List<UserMemoryEntity> = emptyList(),
    val summaries: List<ConversationSummaryEntity> = emptyList(),
    val memoryProfile: MemoryProfileData = MemoryProfileData(),
    val isSynthesizingMemoryProfile: Boolean = false,
    val autoLearnMemory: Boolean = true,
    val isLearningMemory: Boolean = false,
    val kgNodes: List<KgNodeEntity> = emptyList(),
    val kgEdges: List<KgEdgeEntity> = emptyList(),
    val isSyncingKg: Boolean = false,
    val kgMicroQuestionsEnabled: Boolean = true,
    val skillsEnabled: Boolean = true,
    val skills: List<SkillUiItem> = emptyList(),
    val pinnedSkillIds: Set<String> = emptySet(),
    val temporaryPinnedSkillIds: Set<String> = emptySet(),
    val skillReferencesBySkillId: Map<String, List<SkillReferenceFileUiItem>> = emptyMap(),
    val linkedSkillFolderName: String? = null,
    val lastSkillSyncLabel: String = "Belum pernah",
    val isSyncingSkills: Boolean = false,
    val kgWeeklyReflectionEnabled: Boolean = false,
    val kgWeeklyReflectionDay: Int = Calendar.SUNDAY,
    val kgWeeklyReflectionTime: String = "20:00",
    val lastSimilarityScoreLabel: String = "Belum pernah diuji",
    val kronikEntries: List<KronikEntryEntity> = emptyList(),
    val kronikBannerMessage: String? = null,
    val linkkuState: LinkkuUiState = LinkkuUiState(),
    val cuciMoneyState: CuciMoneyUiState = CuciMoneyUiState(),
    val idekuState: IdekuUiState = IdekuUiState(),
    val dailyOsState: DailyOsUiState = DailyOsUiState(),
    val kontenKuState: KontenKuUiState = KontenKuUiState(),
    val deviceLocationOptIn: Boolean = false,
    val toolCallMode: ToolCallMode = ToolCallMode.AUTO,
    val maxTokensPreset: MaxTokensPreset = MaxTokensPreset.NORMAL,
    val ttsEngineMode: TtsEngineMode = TtsEngineMode.AUTO,
    val inspectedTtsProvider: TtsProviderId = TtsProviderId.ELEVENLABS,
    val isTestingTts: Boolean = false,
    val ttsStatusOk: Boolean = false,
    val ttsStatusMessage: String? = null,
    val localPiperStatus: LocalPiperModelStatus = LocalPiperModelStatus(),
    val isImportingLocalPiper: Boolean = false,
    val localPiperError: String? = null,
    val localPiperTestStatusOk: Boolean = false,
    val localPiperTestMessage: String? = null,
    val voiceAutoSendEnabled: Boolean = false,
    val pendingAttachments: List<String> = emptyList(),
    val isCallModeActive: Boolean = false,
    val isCallMicMuted: Boolean = false,
    val isCallSpeakerOn: Boolean = true,
    val callAudioRoute: CallAudioRoute = CallAudioRoute.SPEAKER,
    val bluetoothCallAudioMode: BluetoothCallAudioMode = BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC,
    val assistTriggerAction: AssistTriggerAction = AssistTriggerAction.QUICK_OVERLAY,
    val isCallAudioBusy: Boolean = false,
    val callEngineLabel: String = "Klip Bawaan",
    val pendingOpenApp: String? = null,
    val errorMessage: String? = null,
    val lastErrorDetail: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class AsistenViewModel(application: Application) : AndroidViewModel(application), Live2DStageCallbacks {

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
    private val kgRepository = KnowledgeGraphRepository(kgDao)
    private val behavioralSignalSync = BehavioralSignalSync(db, kgRepository)
    private val asistenPrefs = application.getSharedPreferences("asisten_prefs", Context.MODE_PRIVATE)
    private val skillFileStore = SkillFileStore(application)
    private val skillRegistry = RemSkillRegistry(application, skillDao, skillFileStore)
    private val skillReferenceRetriever = SkillReferenceRetriever(skillDao)
    private val externalSkillSyncManager = ExternalSkillSyncManager(application, asistenPrefs, skillDao)
    private val linkkuPrefs = application.getSharedPreferences("linkku_prefs", Context.MODE_PRIVATE)
    private val cuciPrefs = application.getSharedPreferences("cucimoney_prefs", Context.MODE_PRIVATE)
    private val idekuPrefs = application.getSharedPreferences("ideku_prefs", Context.MODE_PRIVATE)
    private val dailyOsPrefs = application.getSharedPreferences("dailyos_prefs", Context.MODE_PRIVATE)
    private val sseClient = RemCallCoordinator.getSseClient()
    private val memoryClient = MemoryClient(sseClient.httpClient)
    private val kronikMoodClient = KronikMoodClient(sseClient.httpClient)
    private val linkkuMetaClient = LinkkuMetaClient(sseClient.httpClient)
    private val idekuAiClient = IdekuAiClient(sseClient.httpClient)
    private val dailyOsAiClient = DailyOsAiClient(sseClient.httpClient)
    private val kontenKuAiClient = KontenKuAiClient(sseClient.httpClient)
    private val audioManager = RemCallCoordinator.getAudioManager(application)
    private val backupRepository = EcosystemBackupRepository(application)
    private val googleDriveClient = GoogleDriveBackupClient(application, sseClient.httpClient)

    val stageController = WebViewLive2DStageController(this)

    private val _uiState = MutableStateFlow(AsistenUiState())
    val uiState: StateFlow<AsistenUiState> = _uiState.asStateFlow()

    val callState: StateFlow<RemCallSessionState> = RemCallCoordinator.state
    val mouthLevel: StateFlow<Float> = audioManager.mouthLevel

    private val _deviceEvents = MutableSharedFlow<DeviceActionEvent>(extraBufferCapacity = 8)
    val deviceEvents: SharedFlow<DeviceActionEvent> = _deviceEvents.asSharedFlow()

    private val _activeSessionId = MutableStateFlow(0L)
    private val _temporaryMessages = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
    private val nextTempMsgId = AtomicLong(-1L)
    private var lastRegularSessionId: Long = 0L

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _thinkingStatus = MutableStateFlow("")
    val thinkingStatus: StateFlow<String> = _thinkingStatus.asStateFlow()

    private val _idleBubbleText = MutableStateFlow<String?>(null)
    val idleBubbleText: StateFlow<String?> = _idleBubbleText.asStateFlow()

    private var streamJob: Job? = null
    private var memoryProfileJob: Job? = null
    private var kronikSaveJob: Job? = null
    private var exprRevertJob: Job? = null
    private var idleBubbleJob: Job? = null
    private var idleTimerJob: Job? = null
    private var lastBubbleAt = 0L
    private var isForeground = true
    private var isAsistenTabActive = true

    private val promptBuilder = RemPromptBuilder(
        chatDao = chatDao,
        userMemoryDao = userMemoryDao,
        kgRepository = kgRepository,
        kronikDao = kronikDao,
        linkkuDao = linkkuDao,
        remReminderDao = remReminderDao,
        skillRegistry = skillRegistry,
        skillReferenceRetriever = skillReferenceRetriever
    )

    private val searchEngine = LocalArchiveSearchEngine(
        appContext = application,
        kronikDao = kronikDao,
        idekuDao = idekuDao,
        chatDao = chatDao,
        userMemoryDao = userMemoryDao,
        remReminderDao = remReminderDao,
        kgRepository = kgRepository,
        linkkuMetaClient = linkkuMetaClient,
        skillReferenceRetriever = skillReferenceRetriever,
        kontenKuDao = kontenKuDao
    )

    private val actionDispatcher = RemActionDispatcher(
        appContext = application,
        backgroundScope = viewModelScope,
        userMemoryDao = userMemoryDao,
        kgRepository = kgRepository,
        kronikDao = kronikDao,
        linkkuDao = linkkuDao,
        linkkuMetaClient = linkkuMetaClient,
        cuciMoneyDao = cuciMoneyDao,
        idekuDao = idekuDao,
        dailyOsDao = dailyOsDao,
        remReminderDao = remReminderDao,
        wishlistCallbacks = RemSessionStore.createWishlistCallbacks(
            cuciPrefs = cuciPrefs,
            db = db,
            onLastAccSaved = { refreshCuciPrefsIntoState() }
        ),
        onDeviceEvent = { event -> _deviceEvents.tryEmit(event) },
        skillRegistry = skillRegistry,
        chatDao = chatDao,
        kontenKuDao = kontenKuDao
    )

    private val chatOrchestrator = RemChatOrchestrator(
        appContext = application,
        scope = viewModelScope,
        asistenPrefs = asistenPrefs,
        chatDao = chatDao,
        userMemoryDao = userMemoryDao,
        kgRepository = kgRepository,
        behavioralSignalSync = behavioralSignalSync,
        sseClient = sseClient,
        memoryClient = memoryClient,
        audioManager = audioManager,
        promptBuilder = promptBuilder,
        searchEngine = searchEngine,
        actionDispatcher = actionDispatcher,
        callbacks = object : OrchestratorUiCallbacks {
            override fun getSnapshot(): OrchestratorSnapshot = buildOrchestratorSnapshot()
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
                _uiState.update {
                    it.copy(
                        errorMessage = message,
                        lastErrorDetail = message ?: it.lastErrorDetail
                    )
                }
            }
            override fun setPendingOpenApp(app: String?) {
                _uiState.update { it.copy(pendingOpenApp = app) }
            }
            override fun setLearningMemory(learning: Boolean) {
                _uiState.update { it.copy(isLearningMemory = learning) }
            }
            override fun applyExpression(name: String, autoRevert: Boolean) {
                this@AsistenViewModel.applyExpression(name, autoRevert)
            }
            override fun showBanner(message: String) {
                showBannerMessage(message)
            }
            override fun onMemoryMutated(forceRefresh: Boolean) {
                refreshMemoryProfile(force = forceRefresh)
            }
            override fun onDevicePermissionNeeded(event: DeviceActionEvent.RequestPermission) {
                _deviceEvents.tryEmit(event)
            }
            override fun onTemporaryAssistantMessage(message: ChatMessageEntity) {
                val withLocalId = message.copy(id = nextTempMsgId.getAndDecrement())
                _temporaryMessages.update { it + withLocalId }
            }
            override fun onTemporaryActiveSkillsChanged(skillIds: List<String>) {
                _uiState.update { it.copy(temporaryActiveSkillIds = skillIds) }
            }
            override fun resetIdleTimer() {
                this@AsistenViewModel.resetIdleTimer()
            }
            override fun hideIdleBubble() {
                this@AsistenViewModel.hideIdleBubble()
            }
        }
    )

    private data class BubbleLine(val text: String, val audio: String)

    private val idleLines = listOf(
        BubbleLine("💙 Tuan sedang apa?", "idle_1.mp3"),
        BubbleLine("💙 Rem di sini, Tuan.", "idle_2.mp3"),
        BubbleLine("💙 Sudah makan belum, Tuan?", "idle_3.mp3"),
        BubbleLine("💙 Kalau perlu sesuatu, bilang Rem saja.", "idle_4.mp3"),
        BubbleLine("💙 Tuan tidak kelelahan?", "idle_5.mp3"),
        BubbleLine("💙 Rem senang bisa menemani Tuan.", "idle_6.mp3"),
        BubbleLine("💙 Tuan tampak sibuk… ada yang bisa Rem bantu?", "idle_7.mp3"),
    )

    private val headLines = listOf(
        BubbleLine("💙 T-Tuan…?!", "head_1.mp3"),
        BubbleLine("💙 Rem jadi salah tingkah…", "head_2.mp3"),
        BubbleLine("💙 A… apa yang Tuan lakukan…", "head_3.mp3"),
        BubbleLine("💙 T-Tuan, ini tidak pantas…!", "head_4.mp3"),
        BubbleLine("💙 Rem… tidak keberatan, tapi…", "head_5.mp3"),
    )

    private val petLines = listOf(
        BubbleLine("💙 T-Tuan…", "pet_1.mp3"),
        BubbleLine("💙 Rem… tidak keberatan.", "pet_2.mp3"),
        BubbleLine("💙 Ini membuat Rem bahagia.", "pet_3.mp3"),
        BubbleLine("💙 Tuan sangat baik…", "pet_4.mp3"),
        BubbleLine("💙 Rem tersenyum tanpa sadar.", "pet_5.mp3"),
    )

    private val bodyLines = listOf(
        BubbleLine("💙 Ada yang bisa Rem bantu?", "body_1.mp3"),
        BubbleLine("💙 Rem siap, Tuan.", "body_2.mp3"),
        BubbleLine("💙 Tuan mencari Rem?", "body_3.mp3"),
        BubbleLine("💙 Ada sesuatu yang ingin Tuan sampaikan?", "body_4.mp3"),
    )

    private val legLines = listOf(
        BubbleLine("💙 T-Tuan… ke mana Tuan melihat?", "leg_1.mp3"),
        BubbleLine("💙 Rem harap Tuan menjaga pandangan.", "leg_2.mp3"),
        BubbleLine("💙 Rem… jadi malu.", "leg_3.mp3"),
    )

    private fun buildOrchestratorSnapshot(): OrchestratorSnapshot {
        val st = _uiState.value
        return OrchestratorSnapshot(
            profileName = st.profileName,
            memoryProfile = st.memoryProfile,
            isMuted = st.isMuted,
            autoLearnMemory = st.autoLearnMemory,
            kgMicroQuestionsEnabled = st.kgMicroQuestionsEnabled,
            skillsEnabled = st.skillsEnabled,
            currentExpression = st.currentExpression,
            totalKronikCount = st.kronikEntries.size,
            cuciMoneyState = st.cuciMoneyState,
            linkkuState = st.linkkuState,
            idekuState = st.idekuState,
            dailyOsState = st.dailyOsState,
            kontenKuState = st.kontenKuState,
            deviceLocationOptIn = st.deviceLocationOptIn,
            toolCallMode = st.toolCallMode,
            maxTokens = st.maxTokensPreset.tokens,
            ttsEngineMode = st.ttsEngineMode,
            isStageHidden = st.isStageHidden,
            suppressChatAudio = false,
            isTemporaryChat = st.isTemporaryChat,
            temporaryActiveSkillIds = st.temporaryActiveSkillIds,
            pinnedSkillIds = if (st.isTemporaryChat) st.temporaryPinnedSkillIds else st.pinnedSkillIds
        )
    }

    init {
        com.ecosystemku.assistant.data.local.ApiKeyStore.init(application)
        RemCallCoordinator.setChatTtsErrorListener { msg ->
            if (!RemCallCoordinator.isCallActive()) {
                showBannerMessage(TtsAudioManager.formatErrorBanner(msg))
            }
        }
        RemCallCoordinator.attachUiSnapshotProvider(::buildOrchestratorSnapshot)
        refreshAsistenPrefsIntoState()
        startObservers()
    }

    private fun refreshAsistenPrefsIntoState() {
        val app = getApplication<Application>()
        val profileName = asistenPrefs.getString("asisten_profile_name", "Mahfud")
            ?.trim()
            ?.ifBlank { "Mahfud" }
            ?: "Mahfud"
        val muted = asistenPrefs.getBoolean("asisten_muted", false)
        val clipMuted = asistenPrefs.getBoolean("asisten_voice_clip_muted", false)
        val lastBackup = asistenPrefs.getString("asisten_last_backup", "Belum pernah") ?: "Belum pernah"
        val themeMode = asistenPrefs.getString("asisten_theme_mode", "dark") ?: "dark"
        val rawCostume = asistenPrefs.getString("asisten_rem_costume", "maid")
        val remCostume = if (rawCostume == "swimsuit") "swimsuit" else "maid"
        val habitNotifOn = asistenPrefs.getBoolean("asisten_notif_habit_on", true)
        val todoNotifOn = asistenPrefs.getBoolean("asisten_notif_todo_on", true)
        val proactiveSnap = ProactivePrefsKeys.readPreferences(app)
        val autoLearn = asistenPrefs.getBoolean("asisten_auto_learn", true)
        val kgMicroQuestions = asistenPrefs.getBoolean("asisten_kg_micro_questions", true)
        val skillsOn = asistenPrefs.getBoolean("asisten_skills_enabled", true)
        val kgWeeklyOn = asistenPrefs.getBoolean("asisten_kg_weekly_enabled", false)
        val kgWeeklyDay = asistenPrefs.getInt("asisten_kg_weekly_day", Calendar.SUNDAY).coerceIn(Calendar.SUNDAY, Calendar.SATURDAY)
        val kgWeeklyTime = asistenPrefs.getString("asisten_kg_weekly_time", "20:00")?.takeIf { it.contains(":") } ?: "20:00"
        val lastSimilarityLabel = asistenPrefs.getString("asisten_kg_last_similarity", "Belum pernah diuji")
            ?.trim()
            ?.ifBlank { "Belum pernah diuji" }
            ?: "Belum pernah diuji"
        val locOptIn = asistenPrefs.getBoolean("asisten_device_location_opt_in", false)
        val toolMode = ToolCallMode.fromKey(asistenPrefs.getString("asisten_tool_call_mode", ToolCallMode.AUTO.key))
        val maxTok = MaxTokensPreset.fromTokens(asistenPrefs.getInt("asisten_max_tokens_preset", MaxTokensPreset.NORMAL.tokens))
        val ttsMode = TtsEngineMode.fromKey(asistenPrefs.getString("asisten_tts_engine_mode", TtsEngineMode.AUTO.key))
        val btCallAudioMode = BluetoothCallAudioMode.fromKey(
            asistenPrefs.getString(BluetoothCallAudioMode.PREF_KEY, BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC.key)
        )
        val assistTrigger = AssistTriggerAction.fromKey(
            asistenPrefs.getString(AssistTriggerAction.PREF_KEY, AssistTriggerAction.QUICK_OVERLAY.key)
        )
        val voiceAutoSend = asistenPrefs.getBoolean("asisten_voice_auto_send", false)
        val frac = asistenPrefs.getFloat("asisten_stage_fraction", 0.56f).coerceIn(0.35f, 0.70f)
        val stageHidden = asistenPrefs.getBoolean("asisten_stage_hidden", false)
        val rawWallpaper = asistenPrefs.getString("asisten_wallpaper_file", null)?.trim()?.takeIf { it.isNotEmpty() }
        val validWallpaper = rawWallpaper?.takeIf { File(File(app.filesDir, "stage_wallpaper"), it).exists() }
        val wallpaperDim = asistenPrefs.getFloat("asisten_wallpaper_dim", 0.35f).coerceIn(0f, 0.8f)
        val rawMemProfile = asistenPrefs.getString("asisten_memory_profile_json", null)
        val memProfile = if (!rawMemProfile.isNullOrBlank()) {
            runCatching { DailyOsHelpers.json.decodeFromString<MemoryProfileData>(rawMemProfile) }
                .getOrDefault(MemoryProfileData())
        } else {
            MemoryProfileData()
        }
        val aiSnap = ApiKeyStore.snapshot(app)
        val cloudConnected = asistenPrefs.getBoolean(CloudBackupPrefsKeys.PREF_CONNECTED, false)
        val cloudLastBackup = asistenPrefs.getString(CloudBackupPrefsKeys.PREF_LAST_BACKUP, "Belum pernah") ?: "Belum pernah"
        val cloudLastStatus = asistenPrefs.getString(
            CloudBackupPrefsKeys.PREF_LAST_STATUS,
            if (cloudConnected) "Terhubung ke Google Drive" else "Belum terhubung"
        ) ?: "Belum terhubung"
        val cloudSchedule = asistenPrefs.getString(CloudBackupPrefsKeys.PREF_AUTO_SCHEDULE, "off") ?: "off"
        val cloudWifiOnly = asistenPrefs.getBoolean(CloudBackupPrefsKeys.PREF_WIFI_ONLY, true)
        val cloudEnc = ApiKeyStore.hasCloudPassphrase(app)
        audioManager.setTtsMuted(muted)
        audioManager.setClipMuted(clipMuted)
        audioManager.setEngineMode(ttsMode)
        audioManager.setBluetoothAudioMode(btCallAudioMode)
        audioManager.prewarmLocalPiperIfReady()
        audioManager.setChatAudioSuppressed(false)
        val localPiperSnap = audioManager.getLocalPiperStatus()
        val callLabel = audioManager.getCallEngineLabel()
        stageController.setCostume(remCostume)
        applyStageWallpaperToController(validWallpaper, wallpaperDim)
        _uiState.update {
            val nextInspected = when (ttsMode) {
                TtsEngineMode.ELEVENLABS -> TtsProviderId.ELEVENLABS
                TtsEngineMode.FISH_AUDIO -> TtsProviderId.FISH_AUDIO
                else -> it.inspectedTtsProvider
            }
            it.copy(
                profileName = profileName,
                isMuted = muted,
                isVoiceClipMuted = clipMuted,
                lastBackupLabel = lastBackup,
                cloudState = it.cloudState.copy(
                    connected = cloudConnected,
                    lastBackupLabel = cloudLastBackup,
                    lastStatusLabel = cloudLastStatus,
                    autoSchedule = cloudSchedule,
                    wifiOnly = cloudWifiOnly,
                    encryptionEnabled = cloudEnc
                ),
                themeMode = themeMode,
                remCostume = remCostume,
                aiConfig = aiSnap,
                apiConnectionOk = aiSnap.isLlmConfigured,
                apiConnectionLabel = if (aiSnap.isLlmConfigured) {
                    "Siap (${aiSnap.llmModel})"
                } else {
                    "LLM belum diatur"
                },
                notifHabitEnabled = habitNotifOn,
                notifTodoEnabled = todoNotifOn,
                proactiveNotifEnabled = proactiveSnap.enabled,
                proactiveFinanceEnabled = proactiveSnap.financeEnabled,
                proactiveHabitsEnabled = proactiveSnap.habitsEnabled,
                proactiveReflectionEnabled = proactiveSnap.reflectionEnabled,
                proactiveIdeasEnabled = proactiveSnap.ideasEnabled,
                proactiveCalendarEnabled = proactiveSnap.calendarEnabled,
                proactiveQuietStart = proactiveSnap.quietStart,
                proactiveQuietEnd = proactiveSnap.quietEnd,
                autoLearnMemory = autoLearn,
                kgMicroQuestionsEnabled = kgMicroQuestions,
                skillsEnabled = skillsOn,
                linkedSkillFolderName = externalSkillSyncManager.getLinkedFolderDisplayName(),
                lastSkillSyncLabel = formatSkillSyncLabel(
                    externalSkillSyncManager.getLastSyncTimestamp(),
                    externalSkillSyncManager.getLastSyncStatus()
                ),
                kgWeeklyReflectionEnabled = kgWeeklyOn,
                kgWeeklyReflectionDay = kgWeeklyDay,
                kgWeeklyReflectionTime = kgWeeklyTime,
                lastSimilarityScoreLabel = lastSimilarityLabel,
                deviceLocationOptIn = locOptIn,
                toolCallMode = toolMode,
                maxTokensPreset = maxTok,
                ttsEngineMode = ttsMode,
                bluetoothCallAudioMode = btCallAudioMode,
                assistTriggerAction = assistTrigger,
                inspectedTtsProvider = nextInspected,
                localPiperStatus = localPiperSnap,
                callEngineLabel = callLabel,
                voiceAutoSendEnabled = voiceAutoSend,
                memoryProfile = memProfile,
                stageFraction = frac,
                isStageHidden = stageHidden,
                stageWallpaperFile = validWallpaper,
                stageWallpaperDim = wallpaperDim
            )
        }
        syncStageActive()
        val habitTime = dailyOsPrefs.getString("do_notif_habit", "07:00") ?: "07:00"
        val todoTime = dailyOsPrefs.getString("do_notif_todo", "15:00") ?: "15:00"
        DailyOsNotificationHelper.syncSchedules(
            context = app,
            habitEnabled = habitNotifOn,
            habitTime = habitTime,
            todoEnabled = todoNotifOn,
            todoTime = todoTime
        )
        DailyOsNotificationHelper.syncWeeklyReflectionSchedule(
            context = app,
            enabled = kgWeeklyOn,
            dayOfWeek = kgWeeklyDay,
            timeStr = kgWeeklyTime
        )
        ProactiveCheckScheduler.syncSchedule(
            context = app,
            enabled = proactiveSnap.enabled
        )
        CloudBackupScheduler.syncSchedule(
            context = app,
            schedule = if (cloudConnected) cloudSchedule else "off",
            wifiOnly = cloudWifiOnly
        )
    }

    private fun buildRemGreeting(): String = RemSessionStore.buildGreetingMessage(_uiState.value.profileName)

    private suspend fun createSessionWithGreeting(
        title: String = "Obrolan Baru",
        initialActiveSkills: List<String> = emptyList()
    ): Long = RemSessionStore.createSessionWithGreeting(
        chatDao = chatDao,
        profileName = _uiState.value.profileName,
        title = title,
        initialActiveSkills = initialActiveSkills
    )

    private fun startObservers() {
        viewModelScope.launch {
            // Inisialisasi sesi aktif + auto sesi baru jika jeda >= 5 jam atau berganti hari
            val activeId = RemSessionStore.resolveOrCreateActiveSessionId(
                asistenPrefs = asistenPrefs,
                chatDao = chatDao,
                profileName = _uiState.value.profileName
            )
            _activeSessionId.value = activeId
            _uiState.update { it.copy(currentSessionId = activeId) }

            launch {
                chatDao.observeSessions().collect { sessions ->
                    _uiState.update { it.copy(chatSessions = sessions) }
                }
            }

            launch {
                _activeSessionId.collect { sid ->
                    val pinned = if (sid > 0L) loadPinnedSkillIds(sid) else emptySet()
                    _uiState.update { it.copy(pinnedSkillIds = pinned) }
                }
            }

            combine(
                _activeSessionId.flatMapLatest { sid ->
                    if (sid <= 0L) flowOf(emptyList())
                    else chatDao.observeRecentBySession(sid, 150)
                },
                _temporaryMessages,
                _uiState.map { it.isTemporaryChat }.distinctUntilChanged()
            ) { dbMsgs, tempMsgs, isTemp ->
                isTemp to (if (isTemp) tempMsgs else dbMsgs)
            }.collect { (isTemp, list) ->
                if (!isTemp) {
                    val sid = _activeSessionId.value
                    if (sid > 0L && list.isEmpty()) {
                        chatDao.insert(
                            ChatMessageEntity(
                                role = "assistant",
                                content = buildRemGreeting(),
                                sessionId = sid
                            )
                        )
                        return@collect
                    }
                }
                _uiState.update { it.copy(messages = list) }
            }
        }

        // Pisahkan isSpeaking agar _uiState hanya update saat status bicara berubah
        viewModelScope.launch {
            audioManager.isSpeaking.collect { speaking ->
                _uiState.update { it.copy(isSpeaking = speaking) }
            }
        }

        // Sinkronisasi state panggilan dari RemCallCoordinator agar UI tetap selaras
        // baik saat panggilan dimulai dari UI maupun dari gesture TWS / layar mati.
        viewModelScope.launch {
            var prevCallActive = RemCallCoordinator.isCallActive()
            RemCallCoordinator.state.collect { cs ->
                _uiState.update {
                    it.copy(
                        isCallModeActive = cs.isCallActive,
                        isCallMicMuted = cs.isMicMuted,
                        isCallAudioBusy = cs.isCallAudioBusy,
                        callAudioRoute = cs.callAudioRoute,
                        isCallSpeakerOn = cs.callAudioRoute == CallAudioRoute.SPEAKER,
                        callEngineLabel = cs.callEngineLabel,
                        bluetoothCallAudioMode = cs.bluetoothAudioMode
                    )
                }
                if (cs.isCallActive && !cs.isTemporaryChat && cs.activeSessionId > 0L && cs.activeSessionId != _activeSessionId.value) {
                    _activeSessionId.value = cs.activeSessionId
                    _uiState.update { it.copy(currentSessionId = cs.activeSessionId) }
                }
                if (cs.isCallActive != prevCallActive) {
                    prevCallActive = cs.isCallActive
                    if (cs.isCallActive) {
                        idleTimerJob?.cancel()
                        idleTimerJob = null
                        hideIdleBubble()
                    } else {
                        resetIdleTimer()
                    }
                    syncStageActive()
                }
            }
        }

        viewModelScope.launch {
            RemCallCoordinator.bannerMessages.collect { msg ->
                showBannerMessage(msg)
            }
        }

        viewModelScope.launch {
            RemCallCoordinator.errorMessages.collect { err ->
                _uiState.update {
                    it.copy(
                        errorMessage = err,
                        lastErrorDetail = err
                    )
                }
            }
        }

        viewModelScope.launch {
            RemCallCoordinator.deviceEvents.collect { ev ->
                _deviceEvents.tryEmit(ev)
            }
        }

        // Throttle RMS lip-sync ke WebView (~30Hz) dan hindari panggilan redundant saat diam
        viewModelScope.launch {
            var lastSentAt = 0L
            var lastSentLevel = -1f
            var lastSentSpeaking = false
            combine(audioManager.mouthLevel, audioManager.isSpeaking) { level, speaking ->
                level to speaking
            }.collect { (level, speaking) ->
                if (_uiState.value.isCallModeActive || _uiState.value.isStageHidden) return@collect
                val now = android.os.SystemClock.uptimeMillis()
                val stateChanged = speaking != lastSentSpeaking
                val stopSpeakingZero = !speaking && lastSentLevel != 0f
                if (stateChanged || stopSpeakingZero || (speaking && now - lastSentAt >= 33L && kotlin.math.abs(level - lastSentLevel) >= 0.02f)) {
                    lastSentAt = now
                    lastSentLevel = level
                    lastSentSpeaking = speaking
                    stageController.setMouthOpen(level, speaking)
                }
            }
        }

        viewModelScope.launch {
            userMemoryDao.observeAll().collect { items ->
                _uiState.update { it.copy(memories = items) }
            }
        }

        viewModelScope.launch {
            userMemoryDao.observeLatestSummaries(5).collect { items ->
                _uiState.update { it.copy(summaries = items) }
            }
        }

        viewModelScope.launch {
            combine(
                kgDao.observeNodes(),
                kgDao.observeEdges()
            ) { nodes, edges -> nodes to edges }
                .collect { (nodes, edges) ->
                    _uiState.update { it.copy(kgNodes = nodes, kgEdges = edges) }
                }
        }

        viewModelScope.launch {
            kronikDao.observeVisibleEntries().collect { list ->
                _uiState.update { it.copy(kronikEntries = list) }
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            skillRegistry.ensureBuiltinsSeeded()
            skillRegistry.syncInternalFilesToDb()
            val syncRes = externalSkillSyncManager.syncIfConfigured(force = false)
            if (syncRes != null) {
                refreshSkillSyncLabels()
            }
        }

        viewModelScope.launch {
            combine(
                skillDao.observeAllSkills(),
                skillDao.observeAllReferenceChunks()
            ) { skillsList, allChunks ->
                val activeChunks = SkillReferenceRetriever.resolveActiveChunksWithoutShadowed(allChunks)
                val chunksBySkill = activeChunks.groupBy { it.skillId }
                val allChunksBySkill = allChunks.groupBy { it.skillId }

                val uiSkills = skillsList.map { s ->
                    val sActive = chunksBySkill[s.id].orEmpty()
                    val fileNames = sActive.map { it.fileName }.distinct()
                    val parsedNeg = if (s.rawMarkdown.isNotBlank()) {
                        SkillMarkdownParser.parse(s.rawMarkdown, fallbackSlug = s.id).negativeTriggers
                    } else emptyList()
                    SkillUiItem(
                        id = s.id,
                        title = s.title,
                        description = s.description,
                        sourceType = s.sourceType,
                        enabled = s.enabled,
                        isExclusive = s.isExclusive,
                        triggers = SkillJsonListCodec.decode(s.triggersJson),
                        negativeTriggers = parsedNeg,
                        modules = SkillJsonListCodec.decode(s.modulesJson),
                        rawMarkdown = s.rawMarkdown,
                        body = s.body,
                        refFileCount = fileNames.size,
                        refChunkCount = sActive.size
                    )
                }

                val refsMap = allChunksBySkill.mapValues { (skillId, chunks) ->
                    val internalFiles = chunks
                        .filter { it.sourceOrigin == SkillReferenceOrigin.INTERNAL }
                        .map { it.fileName }
                        .toSet()

                    chunks.groupBy { it.fileName to it.sourceOrigin }
                        .entries
                        .sortedWith(compareBy<Map.Entry<Pair<String, String>, List<com.ecosystemku.assistant.data.local.SkillReferenceChunkEntity>>> { it.key.first }.thenBy { it.key.second != SkillReferenceOrigin.INTERNAL })
                        .map { (key, groupChunks) ->
                            val (fileName, origin) = key
                            val diskContent = if (origin == SkillReferenceOrigin.INTERNAL) {
                                skillFileStore.readReferenceFile(skillId, fileName)
                            } else null
                            val displayContent = diskContent ?: groupChunks.sortedBy { it.chunkIndex }
                                .joinToString("\n\n") { c -> "## ${c.sectionTitle}\n\n${c.content}" }
                            SkillReferenceFileUiItem(
                                fileName = fileName,
                                sourceOrigin = origin,
                                chunkCount = groupChunks.size,
                                content = displayContent,
                                isShadowed = origin == SkillReferenceOrigin.EXTERNAL_SAF && fileName in internalFiles
                            )
                        }
                }
                uiSkills to refsMap
            }.collect { (uiSkills, refsMap) ->
                _uiState.update {
                    it.copy(
                        skills = uiSkills,
                        skillReferencesBySkillId = refsMap
                    )
                }
            }
        }

        viewModelScope.launch {
            if (!linkkuPrefs.getBoolean("lk_seeded_cats", false) && linkkuDao.getAllCategories().isEmpty()) {
                linkkuDao.upsertCategories(LinkkuHelpers.DEFAULT_CATEGORIES)
                linkkuPrefs.edit().putBoolean("lk_seeded_cats", true).apply()
            }
            refreshLinkkuPrefsIntoState()
            combine(
                linkkuDao.observeAllLinks(),
                linkkuDao.observeCategories()
            ) { links, cats -> links to cats }
                .collect { (links, cats) ->
                    _uiState.update { state ->
                        state.copy(
                            linkkuState = state.linkkuState.copy(
                                links = links,
                                categories = cats
                            )
                        )
                    }
                }
        }

        viewModelScope.launch {
            seedCuciMoneyIfNeeded()
            refreshCuciPrefsIntoState()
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
                    _uiState.update { state ->
                        val activeBookId = if (books.any { it.id == state.cuciMoneyState.currentBookId }) {
                            state.cuciMoneyState.currentBookId
                        } else {
                            books.firstOrNull()?.id ?: 1L
                        }
                        state.copy(
                            cuciMoneyState = state.cuciMoneyState.copy(
                                books = books,
                                accounts = accounts,
                                categories = categories,
                                members = members,
                                transactions = s.first,
                                masterBudgets = s.second,
                                wishlists = s.third,
                                currentBookId = activeBookId
                            ),
                            idekuState = state.idekuState.copy(
                                wishlists = s.third
                            )
                        )
                    }
                }
        }

        viewModelScope.launch {
            refreshIdekuPrefsIntoState()
            idekuDao.observeAll().collect { items ->
                _uiState.update { state ->
                    state.copy(
                        idekuState = state.idekuState.copy(ideas = items)
                    )
                }
            }
        }

        viewModelScope.launch {
            refreshDailyOsPrefsIntoState()
            combine(
                dailyOsDao.observeHabits(),
                dailyOsDao.observeTodos()
            ) { habits, todos -> habits to todos }
                .collect { (habits, todos) ->
                    _uiState.update { state ->
                        state.copy(
                            dailyOsState = state.dailyOsState.copy(
                                habits = habits,
                                todos = todos
                            )
                        )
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
                _uiState.update { state ->
                    state.copy(
                        kontenKuState = KontenKuUiState(
                            profile = profile,
                            items = items,
                            hooks = hooks
                        )
                    )
                }
            }
        }

        resetIdleTimer()
    }

    fun onInputChanged(value: String) {
        _inputText.value = value
    }

    fun onStageDragDelta(deltaFraction: Float) {
        if (!_uiState.value.isChatOpen || _uiState.value.isStageHidden) return
        when (val outcome = AsistenSessionModeHelpers.computeStageDragOutcome(_uiState.value.stageFraction, deltaFraction)) {
            is StageDragOutcome.HideStage -> setStageHidden(true)
            is StageDragOutcome.Resize -> {
                asistenPrefs.edit().putFloat("asisten_stage_fraction", outcome.clampedFraction).apply()
                _uiState.update {
                    it.copy(stageFraction = outcome.clampedFraction)
                }
            }
        }
    }

    private fun syncStageActive() {
        val st = _uiState.value
        stageController.setActive(
            isForeground && isAsistenTabActive && !st.isCallModeActive && !st.isStageHidden
        )
    }

    fun setStageHidden(hidden: Boolean) {
        if (_uiState.value.isStageHidden == hidden) return
        asistenPrefs.edit().putBoolean("asisten_stage_hidden", hidden).apply()
        _uiState.update { it.copy(isStageHidden = hidden) }
        syncStageActive()
        if (hidden) {
            idleTimerJob?.cancel()
            idleTimerJob = null
            hideIdleBubble()
            showBannerMessage("Panggung Rem disembunyikan — mode chat fokus aktif")
        } else {
            if (_uiState.value.modelError == "renderer_gone") {
                retryModel()
            }
            resetIdleTimer()
            showBannerMessage("Panggung Rem ditampilkan kembali")
        }
    }

    fun toggleStageHidden() {
        setStageHidden(!_uiState.value.isStageHidden)
    }

    fun toggleChatOpen() {
        _uiState.update { it.copy(isChatOpen = !it.isChatOpen) }
    }

    fun showBannerMessage(message: String) {
        _uiState.update { it.copy(kronikBannerMessage = message) }
        viewModelScope.launch {
            delay(4_000L)
            if (_uiState.value.kronikBannerMessage == message) {
                _uiState.update { it.copy(kronikBannerMessage = null) }
            }
        }
    }

    fun setProfileName(name: String) {
        val clean = name.trim().ifBlank { "Mahfud" }.take(40)
        asistenPrefs.edit().putString("asisten_profile_name", clean).apply()
        _uiState.update { it.copy(profileName = clean) }
        showBannerMessage("Profil diperbarui menjadi \"$clean\"")
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        asistenPrefs.edit().putBoolean("asisten_muted", next).apply()
        audioManager.setTtsMuted(next)
        _uiState.update { it.copy(isMuted = next) }
        showBannerMessage(if (next) "Suara TTS Rem dimatikan (voice klip tetap aktif)" else "Suara TTS Rem diaktifkan")
    }

    fun toggleVoiceClipMute() {
        val next = !_uiState.value.isVoiceClipMuted
        asistenPrefs.edit().putBoolean("asisten_voice_clip_muted", next).apply()
        audioManager.setClipMuted(next)
        _uiState.update { it.copy(isVoiceClipMuted = next) }
        showBannerMessage(if (next) "Voice klip bawaan Rem dimatikan" else "Voice klip bawaan Rem diaktifkan")
    }

    fun startTemporaryChatSession() {
        if (_uiState.value.isThinking) return
        viewModelScope.launch {
            audioManager.stop()
            val curTempMsgs = _temporaryMessages.value
            if (_uiState.value.isTemporaryChat && curTempMsgs.none { it.role == "user" }) {
                showBannerMessage("Obrolan temporary sudah siap")
                return@launch
            }
            if (!_uiState.value.isTemporaryChat) {
                val curId = _activeSessionId.value
                if (curId > 0L) {
                    lastRegularSessionId = curId
                }
            } else {
                val oldTempFiles = curTempMsgs.flatMap { ChatAttachmentsCodec.decode(it.attachmentsJson) }
                _temporaryMessages.value = emptyList()
                deleteUnreferencedAttachments(oldTempFiles)
            }
            nextTempMsgId.set(-1L)
            _temporaryMessages.value = listOf(
                AsistenSessionModeHelpers.buildTemporaryGreetingMessage(nextTempMsgId.getAndDecrement())
            )
            _uiState.update {
                it.copy(
                    isTemporaryChat = true,
                    temporaryActiveSkillIds = emptyList(),
                    temporaryPinnedSkillIds = emptySet(),
                    isChatOpen = true
                )
            }
            showBannerMessage("Mode obrolan temporary aktif (Read-Only)")
        }
    }

    fun exitTemporaryChatSession() {
        cancelGeneration()
        viewModelScope.launch {
            audioManager.stop()
            if (_uiState.value.isTemporaryChat) {
                cleanupTemporaryModeState()
            }
            val restoreId = lastRegularSessionId.takeIf { it > 0L && chatDao.getSessionById(it) != null }
                ?: chatDao.getAllSessions().firstOrNull()?.id
                ?: createSessionWithGreeting()
            asistenPrefs.edit().putLong("asisten_current_session_id", restoreId).apply()
            _activeSessionId.value = restoreId
            _uiState.update { it.copy(currentSessionId = restoreId, isTemporaryChat = false) }
            showBannerMessage("Kembali ke obrolan reguler")
        }
    }

    private suspend fun cleanupTemporaryModeState() {
        val tempFiles = _temporaryMessages.value
            .flatMap { ChatAttachmentsCodec.decode(it.attachmentsJson) }
        _temporaryMessages.value = emptyList()
        _uiState.update {
            it.copy(
                isTemporaryChat = false,
                temporaryActiveSkillIds = emptyList(),
                temporaryPinnedSkillIds = emptySet()
            )
        }
        deleteUnreferencedAttachments(tempFiles)
    }

    fun startNewChatSession() {
        if (_uiState.value.isThinking) return
        viewModelScope.launch {
            audioManager.stop()
            if (_uiState.value.isTemporaryChat) {
                cleanupTemporaryModeState()
            }
            val curId = _activeSessionId.value
            if (curId > 0L) {
                val curMsgs = chatDao.getBySessionAsc(curId)
                if (curMsgs.none { it.role == "user" }) {
                    _uiState.update { it.copy(currentSessionId = curId, isTemporaryChat = false) }
                    showBannerMessage("Sesi baru sudah siap")
                    return@launch
                }
            }
            val newId = createSessionWithGreeting()
            lastRegularSessionId = newId
            asistenPrefs.edit().putLong("asisten_current_session_id", newId).apply()
            _activeSessionId.value = newId
            _uiState.update { it.copy(currentSessionId = newId, isTemporaryChat = false) }
            showBannerMessage("Obrolan baru dimulai")
        }
    }

    fun switchChatSession(sessionId: Long) {
        if (_uiState.value.isThinking || sessionId <= 0L) return
        viewModelScope.launch {
            if (chatDao.getSessionById(sessionId) == null) return@launch
            audioManager.stop()
            if (_uiState.value.isTemporaryChat) {
                cleanupTemporaryModeState()
            }
            lastRegularSessionId = sessionId
            asistenPrefs.edit().putLong("asisten_current_session_id", sessionId).apply()
            _activeSessionId.value = sessionId
            _uiState.update { it.copy(currentSessionId = sessionId, isTemporaryChat = false) }
        }
    }

    fun renameChatSession(sessionId: Long, newTitle: String) {
        val clean = newTitle.trim().take(60)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val existing = chatDao.getSessionById(sessionId) ?: return@launch
            chatDao.updateSession(sessionId, clean, existing.updatedAt)
        }
    }

    private fun loadPinnedSkillIds(sessionId: Long): Set<String> {
        if (sessionId <= 0L) return emptySet()
        val raw = asistenPrefs.getString("asisten_pinned_skills_$sessionId", null)
        return SkillJsonListCodec.decode(raw).toSet()
    }

    private fun savePinnedSkillIds(sessionId: Long, pinned: Set<String>) {
        if (sessionId <= 0L) return
        asistenPrefs.edit()
            .putString("asisten_pinned_skills_$sessionId", SkillJsonListCodec.encode(pinned.toList()))
            .apply()
    }

    fun togglePinSkillInSession(skillId: String) {
        val cleanId = skillId.trim()
        if (cleanId.isEmpty() || _uiState.value.isThinking) return
        val skill = _uiState.value.skills.firstOrNull { it.id == cleanId } ?: return
        if (!skill.enabled || skill.isExclusive) return
        val skillTitle = skill.title.ifBlank { cleanId }

        if (_uiState.value.isTemporaryChat) {
            val curPinned = _uiState.value.temporaryPinnedSkillIds
            val nextPinned = if (cleanId in curPinned) {
                curPinned - cleanId
            } else {
                (curPinned + cleanId).toList().takeLast(2).toSet()
            }
            val nextActive = if (cleanId in curPinned) {
                _uiState.value.temporaryActiveSkillIds.filterNot { it == cleanId }
            } else {
                (listOf(cleanId) + _uiState.value.temporaryActiveSkillIds).distinct().take(2)
            }
            _uiState.update {
                it.copy(
                    temporaryPinnedSkillIds = nextPinned,
                    temporaryActiveSkillIds = nextActive
                )
            }
            showBannerMessage(
                if (cleanId in nextPinned) "Skill \"$skillTitle\" dipasang di obrolan temporary"
                else "Skill \"$skillTitle\" dilepas"
            )
            return
        }

        val sid = _activeSessionId.value
        if (sid <= 0L) return
        viewModelScope.launch {
            val session = chatDao.getSessionById(sid) ?: return@launch
            val curPinned = loadPinnedSkillIds(sid)
            val isUnpinning = cleanId in curPinned
            val nextPinned = if (isUnpinning) {
                curPinned - cleanId
            } else {
                (curPinned + cleanId).toList().takeLast(2).toSet()
            }
            savePinnedSkillIds(sid, nextPinned)
            asistenPrefs.edit().putInt("asisten_skill_idle_turns_$sid", 0).apply()

            val currentIds = SkillJsonListCodec.decode(session.activeSkillIdsJson)
            val nextActive = if (isUnpinning) {
                currentIds.filterNot { it == cleanId }
            } else {
                (listOf(cleanId) + currentIds).distinct().take(2)
            }
            chatDao.updateActiveSkills(sid, SkillJsonListCodec.encode(nextActive))
            _uiState.update { it.copy(pinnedSkillIds = nextPinned) }
            showBannerMessage(
                if (isUnpinning) "Skill \"$skillTitle\" dilepas dari sesi ini"
                else "Skill \"$skillTitle\" dipasang di sesi ini"
            )
        }
    }

    fun detachActiveSkillFromSession(skillId: String) {
        val cleanId = skillId.trim()
        if (cleanId.isEmpty() || _uiState.value.isThinking) return
        val skillTitle = _uiState.value.skills.firstOrNull { it.id == cleanId }?.title ?: cleanId
        if (_uiState.value.isTemporaryChat) {
            _uiState.update { state ->
                state.copy(
                    temporaryActiveSkillIds = state.temporaryActiveSkillIds.filterNot { it == cleanId },
                    temporaryPinnedSkillIds = state.temporaryPinnedSkillIds - cleanId
                )
            }
            showBannerMessage("Skill \"$skillTitle\" dilepas dari obrolan temporary")
            return
        }
        val sid = _activeSessionId.value
        if (sid <= 0L) return
        viewModelScope.launch {
            val session = chatDao.getSessionById(sid) ?: return@launch
            val curPinned = loadPinnedSkillIds(sid)
            if (cleanId in curPinned) {
                val nextPinned = curPinned - cleanId
                savePinnedSkillIds(sid, nextPinned)
                _uiState.update { it.copy(pinnedSkillIds = nextPinned) }
            }
            asistenPrefs.edit().putInt("asisten_skill_idle_turns_$sid", 0).apply()
            val currentIds = SkillJsonListCodec.decode(session.activeSkillIdsJson)
            if (cleanId !in currentIds) return@launch
            val remaining = currentIds.filterNot { it == cleanId }
            chatDao.updateActiveSkills(sid, SkillJsonListCodec.encode(remaining))
            showBannerMessage("Skill \"$skillTitle\" dilepas dari sesi ini")
        }
    }

    private suspend fun deleteUnreferencedAttachments(filenames: Collection<String>) {
        if (filenames.isEmpty()) return
        val dbRefs = chatDao.getAll()
            .flatMap { ChatAttachmentsCodec.decode(it.attachmentsJson) }
        val tempRefs = _temporaryMessages.value
            .flatMap { ChatAttachmentsCodec.decode(it.attachmentsJson) }
        val remainingRefs = (dbRefs + tempRefs).toSet()
        val pendingRefs = _uiState.value.pendingAttachments.toSet()
        val toDelete = filenames.filter { it !in remainingRefs && it !in pendingRefs }
        if (toDelete.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                ChatAttachmentStorage.deleteFiles(getApplication(), toDelete)
            }
        }
    }

    fun deleteChatSession(sessionId: Long) {
        if (_uiState.value.isThinking) return
        viewModelScope.launch {
            audioManager.stop()
            val sessionFiles = chatDao.getBySessionAsc(sessionId)
                .flatMap { ChatAttachmentsCodec.decode(it.attachmentsJson) }
            chatDao.deleteBySession(sessionId)
            chatDao.deleteSessionById(sessionId)
            deleteUnreferencedAttachments(sessionFiles)
            if (_activeSessionId.value == sessionId) {
                val remaining = chatDao.getAllSessions()
                val nextId = remaining.firstOrNull()?.id ?: createSessionWithGreeting()
                lastRegularSessionId = nextId
                asistenPrefs.edit().putLong("asisten_current_session_id", nextId).apply()
                _activeSessionId.value = nextId
                _uiState.update { it.copy(currentSessionId = nextId) }
            }
            showBannerMessage("Sesi obrolan dihapus")
        }
    }

    fun deleteSingleMessage(messageId: Long) {
        if (_uiState.value.isThinking) return
        viewModelScope.launch {
            if (_uiState.value.isTemporaryChat || messageId < 0L) {
                val targetFiles = _temporaryMessages.value
                    .firstOrNull { it.id == messageId }
                    ?.let { ChatAttachmentsCodec.decode(it.attachmentsJson) }
                    .orEmpty()
                _temporaryMessages.update { list -> list.filterNot { it.id == messageId } }
                deleteUnreferencedAttachments(targetFiles)
                return@launch
            }
            val targetFiles = chatDao.getMessageById(messageId)
                ?.let { ChatAttachmentsCodec.decode(it.attachmentsJson) }
                .orEmpty()
            chatDao.deleteById(messageId)
            deleteUnreferencedAttachments(targetFiles)
        }
    }

    fun regenerateAssistantMessage(messageId: Long) {
        if (_uiState.value.isThinking) return
        viewModelScope.launch {
            if (_uiState.value.isTemporaryChat) {
                val tempMsgs = _temporaryMessages.value
                val idx = tempMsgs.indexOfFirst { it.id == messageId && it.role == "assistant" }
                if (idx < 0) return@launch
                val prevUser = tempMsgs.take(idx).lastOrNull { it.role == "user" }
                if (prevUser == null) {
                    showBannerMessage("Tidak ada pesan untuk diulangi")
                    return@launch
                }
                audioManager.stop()
                _temporaryMessages.value = tempMsgs.take(idx)
                val tempDocs = tempMsgs.take(idx).flatMap {
                    ChatAttachmentsCodec.decode(it.attachmentsJson)
                        .filter(ChatAttachmentStorage::isDocumentAttachment)
                }
                streamAssistantReply(
                    sessionId = 0L,
                    sourceUserMsgId = prevUser.id,
                    historyOverride = chatOrchestrator.buildHistoryTurns(tempMsgs.take(idx).takeLast(10)),
                    isTemporaryChat = true,
                    docFilesOverride = tempDocs
                )
                return@launch
            }
            val sid = _activeSessionId.value
            if (sid <= 0L) return@launch
            val sessionMsgs = chatDao.getBySessionAsc(sid)
            val idx = sessionMsgs.indexOfFirst { it.id == messageId && it.role == "assistant" }
            if (idx < 0) return@launch
            val prevUser = sessionMsgs.take(idx).lastOrNull { it.role == "user" }
            if (prevUser == null) {
                showBannerMessage("Tidak ada pesan untuk diulangi")
                return@launch
            }
            audioManager.stop()
            chatDao.deleteById(messageId)
            streamAssistantReply(
                sessionId = sid,
                sourceUserMsgId = prevUser.id,
                historyOverride = chatOrchestrator.buildHistoryTurns(sessionMsgs.take(idx).takeLast(10))
            )
        }
    }

    fun clearChatHistoryOnly() {
        if (_uiState.value.isThinking) return
        viewModelScope.launch {
            audioManager.stop()
            if (_uiState.value.isTemporaryChat) {
                val tempFiles = _temporaryMessages.value
                    .flatMap { ChatAttachmentsCodec.decode(it.attachmentsJson) }
                nextTempMsgId.set(-1L)
                _temporaryMessages.value = listOf(
                    AsistenSessionModeHelpers.buildTemporaryGreetingMessage(nextTempMsgId.getAndDecrement())
                )
                _uiState.update { it.copy(temporaryActiveSkillIds = emptyList()) }
                deleteUnreferencedAttachments(tempFiles)
                showBannerMessage("Obrolan temporary dibersihkan")
                return@launch
            }
            val sid = _activeSessionId.value
            if (sid > 0L) {
                val sessionFiles = chatDao.getBySessionAsc(sid)
                    .flatMap { ChatAttachmentsCodec.decode(it.attachmentsJson) }
                chatDao.deleteBySession(sid)
                deleteUnreferencedAttachments(sessionFiles)
                chatDao.updateSession(sid, "Obrolan Baru", System.currentTimeMillis())
                chatDao.updateRollingSummary(sid, null, 0)
                chatDao.updateActiveSkills(sid, "[]")
            } else {
                chatDao.clearAll()
                chatDao.clearAllSessions()
                withContext(Dispatchers.IO) {
                    ChatAttachmentStorage.deleteAll(getApplication())
                }
                val newId = createSessionWithGreeting()
                lastRegularSessionId = newId
                asistenPrefs.edit().putLong("asisten_current_session_id", newId).apply()
                _activeSessionId.value = newId
                _uiState.update { it.copy(currentSessionId = newId) }
            }
            showBannerMessage("Obrolan sesi ini dibersihkan")
        }
    }

    fun setThemeMode(mode: String) {
        val valid = if (mode in listOf("system", "light", "dark")) mode else "dark"
        asistenPrefs.edit().putString("asisten_theme_mode", valid).apply()
        _uiState.update { it.copy(themeMode = valid) }
        val isDark = valid != "light"
        dailyOsPrefs.edit().putBoolean("do_dark_theme", isDark).apply()
        refreshDailyOsPrefsIntoState()
    }

    fun setRemCostume(costume: String) {
        val valid = if (costume == "swimsuit") "swimsuit" else "maid"
        if (_uiState.value.remCostume == valid) return
        asistenPrefs.edit().putString("asisten_rem_costume", valid).apply()
        _uiState.update { it.copy(remCostume = valid, isModelReady = false, modelError = null) }
        stageController.setCostume(valid)
        val label = if (valid == "swimsuit") "Swimsuit" else "Maid"
        showBannerMessage("Kostum Rem diubah ke $label")
    }

    private fun applyStageWallpaperToController(fileName: String?, dimAlpha: Float) {
        val url = fileName
            ?.takeIf { it.isNotBlank() }
            ?.let { "https://appassets.androidplatform.net/wallpaper/$it" }
        stageController.setBackground(url, dimAlpha)
    }

    fun setStageWallpaper(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val savedName = withContext(Dispatchers.IO) {
                decodeAndSaveWallpaperFile(app, uri)
            }
            if (savedName == null) {
                showBannerMessage("Gagal memuat gambar wallpaper")
                return@launch
            }
            asistenPrefs.edit().putString("asisten_wallpaper_file", savedName).apply()
            refreshAsistenPrefsIntoState()
            showBannerMessage("Wallpaper Rem diperbarui")
        }
    }

    fun setStageWallpaperDim(dim: Float) {
        val clamped = dim.coerceIn(0f, 0.8f)
        asistenPrefs.edit().putFloat("asisten_wallpaper_dim", clamped).apply()
        val currentFile = _uiState.value.stageWallpaperFile
        _uiState.update { it.copy(stageWallpaperDim = clamped) }
        applyStageWallpaperToController(currentFile, clamped)
    }

    fun clearStageWallpaper() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            withContext(Dispatchers.IO) {
                File(app.filesDir, "stage_wallpaper").listFiles()?.forEach { it.delete() }
            }
            asistenPrefs.edit().remove("asisten_wallpaper_file").apply()
            refreshAsistenPrefsIntoState()
            showBannerMessage("Wallpaper Rem dikembalikan ke default")
        }
    }

    private fun decodeAndSaveWallpaperFile(app: Application, uri: Uri): String? {
        return runCatching {
            val maxDim = 1600
            val finalBitmap: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(app.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val srcW = info.size.width
                    val srcH = info.size.height
                    val longest = maxOf(srcW, srcH)
                    if (longest > maxDim && srcW > 0 && srcH > 0) {
                        val scale = maxDim.toFloat() / longest.toFloat()
                        val targetW = (srcW * scale).toInt().coerceAtLeast(1)
                        val targetH = (srcH * scale).toInt().coerceAtLeast(1)
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            } else {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                val boundsStream = app.contentResolver.openInputStream(uri) ?: return null
                boundsStream.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }

                val srcW = boundsOpts.outWidth
                val srcH = boundsOpts.outHeight
                if (srcW <= 0 || srcH <= 0) return null

                var sampleSize = 1
                while (maxOf(srcW / sampleSize, srcH / sampleSize) > maxDim) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = app.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return null

                val longest = maxOf(decoded.width, decoded.height)
                if (longest > maxDim) {
                    val scale = maxDim.toFloat() / longest.toFloat()
                    val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                    val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                        if (it !== decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }
            }

            val dir = File(app.filesDir, "stage_wallpaper").apply { mkdirs() }
            val newName = "wallpaper_${System.currentTimeMillis()}.jpg"
            val outFile = File(dir, newName)
            FileOutputStream(outFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            finalBitmap.recycle()

            dir.listFiles()?.forEach { existing ->
                if (existing.name != newName) existing.delete()
            }
            newName
        }.getOrNull()
    }

    fun getAiConfigValue(field: AiConfigField): String =
        ApiKeyStore.getValue(field, getApplication())

    fun saveAiConfigValue(field: AiConfigField, value: String) {
        ApiKeyStore.setValue(field, value, getApplication())
        refreshAsistenPrefsIntoState()
        val label = if (field.isSecret) {
            "${field.title} disimpan di Android Keystore"
        } else {
            "${field.title} diperbarui"
        }
        showBannerMessage(label)
    }

    fun testApiConnection() {
        if (_uiState.value.isTestingApi) return
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingApi = true, apiConnectionLabel = "Menguji…") }
            val (ok, label) = sseClient.testConnection()
            _uiState.update {
                it.copy(
                    isTestingApi = false,
                    apiConnectionOk = ok,
                    apiConnectionLabel = label
                )
            }
            showBannerMessage("Test Koneksi: $label")
        }
    }

    fun setNotifHabitEnabled(enabled: Boolean) {
        asistenPrefs.edit().putBoolean("asisten_notif_habit_on", enabled).apply()
        refreshAsistenPrefsIntoState()
    }

    fun setNotifTodoEnabled(enabled: Boolean) {
        asistenPrefs.edit().putBoolean("asisten_notif_todo_on", enabled).apply()
        refreshAsistenPrefsIntoState()
    }

    fun setNotifTimes(habitTime: String, todoTime: String) {
        dailyOsPrefs.edit()
            .putString("do_notif_habit", habitTime.ifBlank { "07:00" })
            .putString("do_notif_todo", todoTime.ifBlank { "15:00" })
            .apply()
        refreshDailyOsPrefsIntoState()
        refreshAsistenPrefsIntoState()
        showBannerMessage("Jadwal pengingat diperbarui ($habitTime & $todoTime)")
    }

    fun triggerTestNotification() {
        val app = getApplication<Application>()
        val ok = DailyOsNotificationHelper.postTestNotification(app)
        if (ok) {
            showBannerMessage("Notifikasi uji dikirim ke status bar")
        } else {
            showBannerMessage("Izin notifikasi belum diberikan di perangkat")
        }
    }

    fun setProactiveNotifEnabled(enabled: Boolean) {
        asistenPrefs.edit().putBoolean(ProactivePrefsKeys.PREF_ENABLED, enabled).apply()
        refreshAsistenPrefsIntoState()
        showBannerMessage(
            if (enabled) "Notifikasi proaktif lintas modul diaktifkan"
            else "Notifikasi proaktif lintas modul dimatikan"
        )
    }

    fun setProactiveCategoryEnabled(category: ProactiveCategory, enabled: Boolean) {
        val prefKey = when (category) {
            ProactiveCategory.FINANCE -> ProactivePrefsKeys.PREF_FINANCE
            ProactiveCategory.HABITS -> ProactivePrefsKeys.PREF_HABITS
            ProactiveCategory.REFLECTION -> ProactivePrefsKeys.PREF_REFLECTION
            ProactiveCategory.IDEAS -> ProactivePrefsKeys.PREF_IDEAS
            ProactiveCategory.CALENDAR -> ProactivePrefsKeys.PREF_CALENDAR
        }
        asistenPrefs.edit().putBoolean(prefKey, enabled).apply()
        refreshAsistenPrefsIntoState()
    }

    fun setProactiveQuietHours(start: String, end: String) {
        val cleanStart = start.trim().takeIf { it.matches(Regex("\\d{2}:\\d{2}")) } ?: "22:00"
        val cleanEnd = end.trim().takeIf { it.matches(Regex("\\d{2}:\\d{2}")) } ?: "07:00"
        asistenPrefs.edit()
            .putString(ProactivePrefsKeys.PREF_QUIET_START, cleanStart)
            .putString(ProactivePrefsKeys.PREF_QUIET_END, cleanEnd)
            .apply()
        refreshAsistenPrefsIntoState()
        showBannerMessage("Jam tenang diperbarui ($cleanStart – $cleanEnd)")
    }

    fun triggerProactiveCheckNow() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ProactiveCheckRunner.runOnce(app, manualTrigger = true)
            }
            when (result) {
                is ProactiveRunResult.Notified ->
                    showBannerMessage("Notifikasi proaktif dikirim: ${result.alert.title}")
                ProactiveRunResult.NoAlertNeeded ->
                    showBannerMessage("Semua modul aman, belum ada pengingat proaktif saat ini")
                ProactiveRunResult.PermissionMissing ->
                    showBannerMessage("Izin notifikasi belum diberikan di perangkat")
                ProactiveRunResult.Disabled ->
                    showBannerMessage("Notifikasi proaktif sedang dimatikan")
            }
        }
    }

    fun setAutoLearnMemory(enabled: Boolean) {
        asistenPrefs.edit().putBoolean("asisten_auto_learn", enabled).apply()
        _uiState.update { it.copy(autoLearnMemory = enabled) }
    }

    fun setDeviceLocationOptIn(enabled: Boolean) {
        asistenPrefs.edit().putBoolean("asisten_device_location_opt_in", enabled).apply()
        _uiState.update { it.copy(deviceLocationOptIn = enabled) }
    }

    fun setToolCallMode(mode: ToolCallMode) {
        asistenPrefs.edit().putString("asisten_tool_call_mode", mode.key).apply()
        _uiState.update { it.copy(toolCallMode = mode) }
    }

    fun setMaxTokensPreset(preset: MaxTokensPreset) {
        asistenPrefs.edit().putInt("asisten_max_tokens_preset", preset.tokens).apply()
        _uiState.update { it.copy(maxTokensPreset = preset) }
    }

    fun setTtsEngineMode(mode: TtsEngineMode) {
        asistenPrefs.edit().putString("asisten_tts_engine_mode", mode.key).apply()
        audioManager.setEngineMode(mode)
        audioManager.prewarmLocalPiperIfReady()
        _uiState.update {
            val nextInspected = when (mode) {
                TtsEngineMode.ELEVENLABS -> TtsProviderId.ELEVENLABS
                TtsEngineMode.FISH_AUDIO -> TtsProviderId.FISH_AUDIO
                else -> it.inspectedTtsProvider
            }
            it.copy(
                ttsEngineMode = mode,
                inspectedTtsProvider = nextInspected,
                callEngineLabel = audioManager.getCallEngineLabel(),
                ttsStatusMessage = null
            )
        }
    }

    fun setBluetoothCallAudioMode(mode: BluetoothCallAudioMode) {
        asistenPrefs.edit().putString(BluetoothCallAudioMode.PREF_KEY, mode.key).apply()
        RemCallCoordinator.setBluetoothAudioMode(getApplication(), mode)
        _uiState.update { it.copy(bluetoothCallAudioMode = mode) }
        showBannerMessage("Mode audio Bluetooth: ${mode.label}")
    }

    fun setAssistTriggerAction(action: AssistTriggerAction) {
        asistenPrefs.edit().putString(AssistTriggerAction.PREF_KEY, action.key).apply()
        _uiState.update { it.copy(assistTriggerAction = action) }
        showBannerMessage("Aksi gesture Asisten/TWS: ${action.label}")
    }

    fun selectInspectedTtsProvider(providerId: TtsProviderId) {
        _uiState.update {
            it.copy(
                inspectedTtsProvider = providerId,
                ttsStatusMessage = null
            )
        }
    }

    fun getTtsFieldValue(providerId: TtsProviderId, kind: TtsFieldKind): String =
        ApiKeyStore.getTtsField(providerId, kind, getApplication())

    fun saveTtsFieldValue(providerId: TtsProviderId, kind: TtsFieldKind, value: String) {
        val app = getApplication<Application>()
        ApiKeyStore.setTtsField(providerId, kind, value, app)
        refreshAsistenPrefsIntoState()
        _uiState.update { it.copy(ttsStatusMessage = null) }
        val providerLabel = providerId.label
        val label = if (kind.isSecret) {
            "${kind.title} $providerLabel disimpan di Android Keystore"
        } else if (kind == TtsFieldKind.LANGUAGE) {
            val norm = TtsLanguagePreset.normalizeCode(value, providerId.let {
                com.ecosystemku.assistant.data.audio.TtsProviderRegistry.get(it).spec.defaultLanguageCode
            })
            "Bahasa TTS $providerLabel diatur ke ${TtsLanguagePreset.displayLabel(norm)}"
        } else {
            "${kind.title} $providerLabel diperbarui"
        }
        showBannerMessage(label)
    }

    fun setVoiceAutoSendEnabled(enabled: Boolean) {
        asistenPrefs.edit().putBoolean("asisten_voice_auto_send", enabled).apply()
        _uiState.update { it.copy(voiceAutoSendEnabled = enabled) }
    }

    fun importLocalPiperModel(uri: Uri) {
        if (_uiState.value.isImportingLocalPiper) return
        _uiState.update {
            it.copy(
                isImportingLocalPiper = true,
                localPiperError = null,
                localPiperTestMessage = null
            )
        }
        viewModelScope.launch {
            try {
                val res = audioManager.importLocalPiperModel(uri)
                res.onSuccess { status ->
                    _uiState.update {
                        it.copy(
                            localPiperStatus = status,
                            localPiperError = null,
                            localPiperTestStatusOk = true,
                            localPiperTestMessage = "Model berhasil dipasang (${status.displayLabel})",
                            callEngineLabel = audioManager.getCallEngineLabel()
                        )
                    }
                    showBannerMessage("Model Piper Lokal berhasil dipasang (${status.displayLabel})")
                }.onFailure { err ->
                    val msg = err.message?.takeIf { it.isNotBlank() }
                        ?: "Gagal mengimpor paket model ZIP Piper."
                    _uiState.update {
                        it.copy(
                            localPiperStatus = audioManager.getLocalPiperStatus(),
                            localPiperError = msg,
                            localPiperTestStatusOk = false,
                            localPiperTestMessage = null
                        )
                    }
                    showBannerMessage(msg)
                }
            } finally {
                _uiState.update { it.copy(isImportingLocalPiper = false) }
            }
        }
    }

    fun deleteLocalPiperModel() {
        if (_uiState.value.isImportingLocalPiper) return
        viewModelScope.launch {
            val status = audioManager.deleteLocalPiperModel()
            _uiState.update {
                it.copy(
                    localPiperStatus = status,
                    localPiperError = null,
                    localPiperTestStatusOk = false,
                    localPiperTestMessage = null,
                    callEngineLabel = audioManager.getCallEngineLabel()
                )
            }
            showBannerMessage("Model suara Piper Lokal dihapus.")
        }
    }

    fun testLocalPiperVoice() {
        if (_uiState.value.isTestingTts || _uiState.value.isImportingLocalPiper) return
        _uiState.update {
            it.copy(
                isTestingTts = true,
                localPiperTestStatusOk = false,
                localPiperTestMessage = "Menguji Piper Lokal…",
                localPiperError = null
            )
        }
        viewModelScope.launch {
            try {
                val res = audioManager.playLocalPiperTestSample(_uiState.value.profileName)
                res.onSuccess {
                    val msg = "Piper Lokal aktif (Indonesia (id))"
                    _uiState.update {
                        it.copy(
                            localPiperTestStatusOk = true,
                            localPiperTestMessage = msg
                        )
                    }
                    showBannerMessage(msg)
                }.onFailure { err ->
                    val rawErr = err.message?.takeIf { it.isNotBlank() }
                        ?: "Gagal menjalankan suara Piper Lokal."
                    _uiState.update {
                        it.copy(
                            localPiperTestStatusOk = false,
                            localPiperTestMessage = rawErr,
                            localPiperError = rawErr
                        )
                    }
                    showBannerMessage(TtsAudioManager.formatErrorBanner(rawErr))
                }
            } finally {
                _uiState.update { it.copy(isTestingTts = false) }
            }
        }
    }

    fun testCloudTtsVoice(providerId: TtsProviderId) {
        if (_uiState.value.isTestingTts) return
        _uiState.update {
            it.copy(
                isTestingTts = true,
                ttsStatusOk = false,
                ttsStatusMessage = "Menguji ${providerId.label}…"
            )
        }
        viewModelScope.launch {
            try {
                val res = audioManager.playTestSample(
                    providerId = providerId,
                    profileName = _uiState.value.profileName
                )
                res.onSuccess {
                    val langLabel = TtsLanguagePreset.displayLabel(
                        ApiKeyStore.getTtsField(providerId, TtsFieldKind.LANGUAGE, getApplication())
                    )
                    val msg = "${providerId.label} aktif ($langLabel)"
                    _uiState.update {
                        it.copy(
                            ttsStatusOk = true,
                            ttsStatusMessage = msg
                        )
                    }
                    showBannerMessage(msg)
                }.onFailure { err ->
                    val rawErr = err.message?.takeIf { it.isNotBlank() }
                        ?: "Gagal memutar ${providerId.label}. Periksa API Key, Voice ID, Model, atau koneksi internet."
                    val formattedErr = TtsAudioManager.formatErrorBanner(rawErr)
                    _uiState.update {
                        it.copy(
                            ttsStatusOk = false,
                            ttsStatusMessage = rawErr
                        )
                    }
                    showBannerMessage(formattedErr)
                }
            } finally {
                _uiState.update { it.copy(isTestingTts = false) }
            }
        }
    }

    fun addManualMemory(category: String, factLabel: String, factValue: String) {
        val cleanVal = factValue.trim()
        if (cleanVal.isEmpty()) return
        val baseKey = factLabel.trim().lowercase()
            .replace(Regex("[^a-z0-9_]+"), "_")
            .trim('_')
            .take(48)
        val finalKey = if (baseKey.length >= 2) baseKey else "catatan_${System.currentTimeMillis()}"
        viewModelScope.launch {
            userMemoryDao.upsertByFactKey(
                category = category.ifBlank { "catatan" },
                factKey = finalKey,
                factValue = cleanVal.take(180),
                confidence = 1.0f,
                sourceMessageId = null
            )
            refreshMemoryProfile(force = true)
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch {
            userMemoryDao.deleteById(id)
            refreshMemoryProfile(force = true)
        }
    }

    fun deleteSummary(id: Long) {
        viewModelScope.launch {
            userMemoryDao.deleteSummaryById(id)
            refreshMemoryProfile(force = true)
        }
    }

    fun cleanupNoisyMemories() {
        viewModelScope.launch {
            val noisyFacts = userMemoryDao.getAllMemories().filter { m ->
                MemoryNoiseFilter.isNoisyFact(m.category, m.factKey, m.factValue)
            }
            val noisySummaries = userMemoryDao.getAllSummaries().filter { s ->
                MemoryNoiseFilter.isNoisySummary(s.summaryText)
            }
            noisyFacts.forEach { userMemoryDao.deleteById(it.id) }
            noisySummaries.forEach { userMemoryDao.deleteSummaryById(it.id) }
            if (noisyFacts.isNotEmpty() || noisySummaries.isNotEmpty()) {
                showBannerMessage("Dibersihkan: ${noisyFacts.size} fakta sementara & ${noisySummaries.size} rangkuman rutin")
                refreshMemoryProfile(force = false)
            } else {
                showBannerMessage("Tidak ada fakta sementara atau rangkuman rutin yang perlu dibersihkan")
            }
        }
    }

    fun refreshMemoryProfile(force: Boolean = true) {
        if (!force && memoryProfileJob?.isActive == true) return
        if (!ApiKeyStore.isLlmConfigured(getApplication())) {
            if (force) showBannerMessage("LLM belum diatur di Setelan")
            return
        }
        if (force) {
            memoryProfileJob?.cancel()
        }
        var launchedJob: Job? = null
        launchedJob = viewModelScope.launch {
            val allMemories = userMemoryDao.getActiveMemories()
            val allSummaries = userMemoryDao.getLatestSummaries(10)
            if (allMemories.isEmpty() && allSummaries.isEmpty()) {
                clearMemoryProfile(showBanner = false)
                return@launch
            }
            val current = _uiState.value.memoryProfile
            if (!force && current.manuallyEdited) {
                return@launch
            }
            if (!force && current.sections.isNotEmpty() &&
                System.currentTimeMillis() - current.updatedAt < 45_000L
            ) {
                return@launch
            }
            _uiState.update { it.copy(isSynthesizingMemoryProfile = true) }
            try {
                val res = memoryClient.synthesizeProfileSummaryResult(allMemories, allSummaries)
                res.onSuccess { synthesized ->
                    val encoded = DailyOsHelpers.json.encodeToString(synthesized)
                    asistenPrefs.edit().putString("asisten_memory_profile_json", encoded).apply()
                    _uiState.update { it.copy(memoryProfile = synthesized) }
                    if (force && synthesized.sections.isNotEmpty()) {
                        showBannerMessage("Ringkasan Memori diperbarui")
                    }
                }.onFailure { err ->
                    if (force) {
                        val detail = err.message?.takeIf { it.isNotBlank() } ?: "kesalahan tidak diketahui"
                        showBannerMessage("Gagal menyusun Ringkasan Memori: $detail")
                    }
                }
            } finally {
                if (memoryProfileJob === launchedJob) {
                    _uiState.update { it.copy(isSynthesizingMemoryProfile = false) }
                }
            }
        }
        memoryProfileJob = launchedJob
    }

    fun saveMemoryProfileSection(index: Int?, title: String, body: String) {
        val cleanTitle = title.trim().take(60)
        val cleanBody = body.trim().take(800)
        if (cleanTitle.isBlank() || cleanBody.isBlank()) return
        val current = _uiState.value.memoryProfile
        val updatedSections = current.sections.toMutableList()
        val item = MemoryProfileSectionDto(title = cleanTitle, body = cleanBody)
        if (index != null && index in updatedSections.indices) {
            updatedSections[index] = item
        } else {
            updatedSections.add(item)
        }
        val next = MemoryProfileData(
            sections = updatedSections,
            updatedAt = System.currentTimeMillis(),
            manuallyEdited = true
        )
        val encoded = DailyOsHelpers.json.encodeToString(next)
        asistenPrefs.edit().putString("asisten_memory_profile_json", encoded).apply()
        _uiState.update { it.copy(memoryProfile = next) }
        showBannerMessage(if (index != null) "Bagian ringkasan diperbarui" else "Bagian ringkasan ditambahkan")
    }

    fun deleteMemoryProfileSection(index: Int) {
        val current = _uiState.value.memoryProfile
        if (index !in current.sections.indices) return
        val updatedSections = current.sections.toMutableList().apply { removeAt(index) }
        if (updatedSections.isEmpty()) {
            clearMemoryProfile(showBanner = true)
            return
        }
        val next = MemoryProfileData(
            sections = updatedSections,
            updatedAt = System.currentTimeMillis(),
            manuallyEdited = true
        )
        val encoded = DailyOsHelpers.json.encodeToString(next)
        asistenPrefs.edit().putString("asisten_memory_profile_json", encoded).apply()
        _uiState.update { it.copy(memoryProfile = next) }
        showBannerMessage("Bagian ringkasan dihapus")
    }

    fun clearMemoryProfile(showBanner: Boolean = true) {
        asistenPrefs.edit().remove("asisten_memory_profile_json").apply()
        _uiState.update { it.copy(memoryProfile = MemoryProfileData()) }
        if (showBanner) showBannerMessage("Ringkasan Memori dihapus")
    }

    fun setKgMicroQuestionsEnabled(enabled: Boolean) {
        asistenPrefs.edit().putBoolean("asisten_kg_micro_questions", enabled).apply()
        _uiState.update { it.copy(kgMicroQuestionsEnabled = enabled) }
        showBannerMessage(
            if (enabled) "Pertanyaan refleksi ringan diaktifkan"
            else "Pertanyaan refleksi ringan dimatikan"
        )
    }

    fun setSkillsEnabled(enabled: Boolean) {
        asistenPrefs.edit().putBoolean("asisten_skills_enabled", enabled).apply()
        _uiState.update { it.copy(skillsEnabled = enabled) }
        showBannerMessage(
            if (enabled) "Mode Keahlian Adaptif diaktifkan"
            else "Mode Keahlian Adaptif dimatikan"
        )
    }

    private fun formatSkillSyncLabel(tsMs: Long, status: String): String {
        if (tsMs <= 0L) return status.ifBlank { "Belum pernah" }
        val fmt = SimpleDateFormat("dd MMM HH:mm", Locale("in", "ID")).format(Date(tsMs))
        return if (status.isBlank()) fmt else "$fmt • $status"
    }

    private fun refreshSkillSyncLabels() {
        _uiState.update {
            it.copy(
                linkedSkillFolderName = externalSkillSyncManager.getLinkedFolderDisplayName(),
                lastSkillSyncLabel = formatSkillSyncLabel(
                    externalSkillSyncManager.getLastSyncTimestamp(),
                    externalSkillSyncManager.getLastSyncStatus()
                )
            )
        }
    }

    fun linkSkillFolder(treeUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingSkills = true) }
            val res = externalSkillSyncManager.linkAndSyncFolder(treeUri)
            _uiState.update { it.copy(isSyncingSkills = false) }
            refreshSkillSyncLabels()
            showBannerMessage(res.message)
        }
    }

    fun syncExternalSkillsNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingSkills = true) }
            val res = externalSkillSyncManager.syncIfConfigured(force = true)
            _uiState.update { it.copy(isSyncingSkills = false) }
            refreshSkillSyncLabels()
            showBannerMessage(res?.message ?: "Belum ada folder HP yang terhubung")
        }
    }

    fun unlinkSkillFolder() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingSkills = true) }
            val res = externalSkillSyncManager.unlinkFolder()
            _uiState.update { it.copy(isSyncingSkills = false) }
            refreshSkillSyncLabels()
            showBannerMessage(res.message)
        }
    }

    fun toggleSkillEnabled(skillId: String, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            skillDao.setSkillEnabled(skillId, enabled, System.currentTimeMillis())
        }
    }

    fun saveManualSkill(
        slug: String?,
        title: String,
        description: String,
        triggersRaw: String,
        modules: List<String>,
        body: String,
        negativeTriggersRaw: String = ""
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val triggers = triggersRaw.split(',', ';', '\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val negativeTriggers = negativeTriggersRaw.split(',', ';', '\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val saved = skillRegistry.saveInternalSkill(
                requestedSlug = slug,
                title = title,
                description = description,
                triggers = triggers,
                modules = modules,
                body = body,
                negativeTriggers = negativeTriggers
            )
            showBannerMessage("Skill '${saved.title}' disimpan")
        }
    }

    fun forkSkillToInternal(skillId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val forked = skillRegistry.forkSkillToInternal(skillId)
            if (forked != null) {
                showBannerMessage("Disalin ke internal: '${forked.title}'")
            } else {
                showBannerMessage("Gagal menduplikasi skill")
            }
        }
    }

    fun deleteInternalSkill(skillId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = skillRegistry.deleteInternalSkill(skillId)
            if (deleted) {
                showBannerMessage("Skill dihapus")
            } else {
                showBannerMessage("Skill bawaan/folder HP tidak bisa dihapus langsung")
            }
        }
    }

    fun saveInternalReferenceFile(skillId: String, fileName: String, content: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val (skill, chunkCount) = skillRegistry.appendOrReplaceReference(
                skillId = skillId,
                fileName = fileName,
                sectionTitle = null,
                content = content,
                append = false
            )
            showBannerMessage("Referensi '${skill.title}' diindeks ($chunkCount bagian)")
        }
    }

    fun deleteInternalReferenceFile(skillId: String, fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            skillRegistry.deleteInternalReference(skillId, fileName)
            showBannerMessage("Referensi '$fileName' dihapus")
        }
    }

    suspend fun parseMarkdownImportCandidate(uri: Uri): MarkdownImportCandidate? = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val rawText = runCatching {
            app.contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@withContext null

        var displayName = "catatan.md"
        runCatching {
            app.contentResolver.query(
                uri,
                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)?.trim()
                        if (!name.isNullOrEmpty()) displayName = name
                    }
                }
            }
        }

        val fallbackSlug = SkillMarkdownParser.slugify(displayName.removeSuffix(".md"))
        val parsed = SkillMarkdownParser.parse(rawText, fallbackSlug = fallbackSlug)
        val looksLikeSkill = parsed.hasFrontmatter &&
            (parsed.description.isNotBlank() || parsed.triggers.isNotEmpty() || parsed.modules.isNotEmpty() || displayName.equals("SKILL.md", ignoreCase = true))

        MarkdownImportCandidate(
            fileName = displayName,
            rawText = rawText,
            parsed = parsed,
            looksLikeSkillDefinition = looksLikeSkill
        )
    }

    fun importNewSkillFromCandidate(candidate: MarkdownImportCandidate) {
        viewModelScope.launch(Dispatchers.IO) {
            val p = candidate.parsed
            val cleanTitle = p.name.ifBlank {
                candidate.fileName.removeSuffix(".md").replace('-', ' ').trim().ifBlank { "Skill Impor" }
            }
            val saved = skillRegistry.saveInternalSkill(
                requestedSlug = SkillMarkdownParser.slugify(cleanTitle),
                title = cleanTitle,
                description = p.description,
                triggers = p.triggers,
                modules = p.modules,
                body = p.body,
                negativeTriggers = p.negativeTriggers
            )
            showBannerMessage("Skill '${saved.title}' diimpor & siap dipakai")
        }
    }

    fun importReferenceFromCandidate(skillId: String, candidate: MarkdownImportCandidate) {
        viewModelScope.launch(Dispatchers.IO) {
            val (skill, chunkCount) = skillRegistry.appendOrReplaceReference(
                skillId = skillId,
                fileName = candidate.fileName,
                sectionTitle = null,
                content = candidate.rawText,
                append = false
            )
            showBannerMessage("Referensi dipasang ke '${skill.title}' ($chunkCount bagian)")
        }
    }

    fun setKgWeeklyReflectionEnabled(enabled: Boolean) {
        val app = getApplication<Application>()
        asistenPrefs.edit().putBoolean("asisten_kg_weekly_enabled", enabled).apply()
        _uiState.update { it.copy(kgWeeklyReflectionEnabled = enabled) }
        val st = _uiState.value
        com.ecosystemku.assistant.notifications.DailyOsNotificationHelper.syncWeeklyReflectionSchedule(
            context = app,
            enabled = enabled,
            dayOfWeek = st.kgWeeklyReflectionDay,
            timeStr = st.kgWeeklyReflectionTime
        )
        if (enabled && !com.ecosystemku.assistant.notifications.DailyOsNotificationHelper.hasNotificationPermission(app)) {
            _deviceEvents.tryEmit(
                DeviceActionEvent.RequestPermission(android.Manifest.permission.POST_NOTIFICATIONS, "Notifikasi")
            )
        }
        showBannerMessage(
            if (enabled) "Pengingat refleksi mingguan diaktifkan"
            else "Pengingat refleksi mingguan dimatikan"
        )
    }

    fun setKgWeeklyReflectionSchedule(dayOfWeek: Int, timeStr: String) {
        val app = getApplication<Application>()
        val cleanDay = dayOfWeek.coerceIn(Calendar.SUNDAY, Calendar.SATURDAY)
        val cleanTime = timeStr.trim().takeIf { it.matches(Regex("\\d{2}:\\d{2}")) } ?: "20:00"
        asistenPrefs.edit()
            .putInt("asisten_kg_weekly_day", cleanDay)
            .putString("asisten_kg_weekly_time", cleanTime)
            .apply()
        _uiState.update {
            it.copy(
                kgWeeklyReflectionDay = cleanDay,
                kgWeeklyReflectionTime = cleanTime
            )
        }
        com.ecosystemku.assistant.notifications.DailyOsNotificationHelper.syncWeeklyReflectionSchedule(
            context = app,
            enabled = _uiState.value.kgWeeklyReflectionEnabled,
            dayOfWeek = cleanDay,
            timeStr = cleanTime
        )
        showBannerMessage("Jadwal refleksi mingguan diperbarui ($cleanTime)")
    }

    fun syncKnowledgeGraphSignals(silent: Boolean = false) {
        if (_uiState.value.isSyncingKg) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingKg = true) }
            try {
                behavioralSignalSync.syncAll(_uiState.value.profileName)
                chatOrchestrator.lastBehavioralKgSyncAt = System.currentTimeMillis()
                if (!silent) {
                    showBannerMessage("Sinyal Knowledge Graph disinkronkan")
                }
            } finally {
                _uiState.update { it.copy(isSyncingKg = false) }
            }
        }
    }

    fun ensureKgSyncedOnce() {
        if (chatOrchestrator.lastBehavioralKgSyncAt == 0L) {
            syncKnowledgeGraphSignals(silent = true)
        }
    }

    fun addManualKgEdge(
        fromType: String,
        fromLabel: String,
        relation: String,
        toType: String,
        toLabel: String,
        evidence: String,
        replacesLabel: String = ""
    ) {
        if (fromLabel.isBlank() || toLabel.isBlank()) return
        viewModelScope.launch {
            val ok = kgRepository.addManualEdge(
                profileName = _uiState.value.profileName,
                fromType = fromType,
                fromLabel = fromLabel,
                relation = relation,
                toType = toType,
                toLabel = toLabel,
                evidence = evidence,
                replacesLabel = replacesLabel
            )
            if (ok) {
                showBannerMessage("Koneksi Knowledge Graph ditambahkan")
            } else {
                showBannerMessage("Simpul sumber dan tujuan tidak boleh sama")
            }
        }
    }

    fun markKgEdgeHistorical(edgeId: Long) {
        viewModelScope.launch {
            kgRepository.markEdgeHistorical(edgeId)
            showBannerMessage("Relasi ditandai historis (bobot diturunkan)")
        }
    }

    fun updateKgNode(nodeId: Long, label: String, summary: String) {
        if (label.isBlank()) return
        viewModelScope.launch {
            kgRepository.updateNodeDetails(nodeId, label, summary)
            showBannerMessage("Simpul Knowledge Graph diperbarui")
        }
    }

    fun deleteKgNode(nodeId: Long) {
        viewModelScope.launch {
            val target = kgDao.getNodeById(nodeId)
            if (target?.nodeType == "SELF") {
                showBannerMessage("Simpul pusat SELF tidak dapat dihapus")
                return@launch
            }
            kgRepository.deleteNode(nodeId)
            showBannerMessage("Simpul Knowledge Graph dihapus")
        }
    }

    fun deleteKgEdge(edgeId: Long) {
        viewModelScope.launch {
            kgRepository.deleteEdge(edgeId)
            showBannerMessage("Relasi Knowledge Graph dihapus")
        }
    }

    fun clearKnowledgeGraph() {
        viewModelScope.launch {
            kgDao.clearAll()
            chatOrchestrator.lastBehavioralKgSyncAt = 0L
            showBannerMessage("Knowledge Graph dibersihkan")
        }
    }

    suspend fun buildDigitalTwinJson(): String {
        val memories = userMemoryDao.getAllMemories()
        val summaries = userMemoryDao.getLatestSummaries(30)
        return kgRepository.exportDigitalTwinJson(
            profileName = _uiState.value.profileName,
            memories = memories,
            summaries = summaries
        )
    }

    fun validateKgNodeCorrect(nodeId: Long) {
        viewModelScope.launch {
            kgRepository.validateNodeCorrect(nodeId)
            showBannerMessage("Simpul ditandai benar (keyakinan dinaikkan)")
        }
    }

    fun validateKgNodeWrong(nodeId: Long) {
        viewModelScope.launch {
            kgRepository.validateNodeWrong(nodeId)
            showBannerMessage("Simpul ditandai keliru & diusangkan (riwayat tetap disimpan)")
        }
    }

    fun replaceKgNodeEvolution(
        oldNodeId: Long,
        newType: String,
        newLabel: String,
        relationToSelf: String,
        evidence: String
    ) {
        if (newLabel.isBlank()) return
        viewModelScope.launch {
            val ok = kgRepository.replaceNodeWithNew(
                profileName = _uiState.value.profileName,
                oldNodeId = oldNodeId,
                newType = newType,
                newLabel = newLabel,
                relationToSelf = relationToSelf,
                evidence = evidence
            )
            if (ok) {
                showBannerMessage("Evolusi simpul dicatat (simpul lama diarsipkan)")
            } else {
                showBannerMessage("Gagal mengganti simpul: label baru tidak boleh sama dengan yang lama")
            }
        }
    }

    fun compactOldKgNodes() {
        viewModelScope.launch {
            val compacted = kgRepository.compactOldDeprecatedNodes(olderThanDays = 90)
            asistenPrefs.edit().putLong("asisten_kg_last_compact_at", System.currentTimeMillis()).apply()
            if (compacted > 0) {
                showBannerMessage("$compacted simpul usang (>90 hari) dipadatkan menjadi ringkasan riwayat")
            } else {
                showBannerMessage("Belum ada simpul usang >90 hari untuk dipadatkan (DIRI & NILAI tetap utuh)")
            }
        }
    }

    suspend fun runOfflineSimilarityBenchmark(): SimilarityRunReport {
        val nodes = _uiState.value.kgNodes
        val edges = _uiState.value.kgEdges
        val activeMemories = userMemoryDao.getTopMemories(100)
        val report = SimilarityBenchmark.evaluateOfflineCoverage(
            nodes = nodes,
            edges = edges,
            memories = activeMemories
        )
        saveSimilarityReportSummary(report)
        return report
    }

    suspend fun runLiveSimilarityBenchmark(): Result<SimilarityRunReport> {
        if (!ApiKeyStore.isLlmConfigured(getApplication())) {
            return Result.failure(IllegalStateException("LLM belum diatur. Isi Base URL, Model, & API Key di Setelan."))
        }
        val nodes = _uiState.value.kgNodes
        val edges = _uiState.value.kgEdges
        val activeMemories = userMemoryDao.getTopMemories(100)
        val res = SimilarityBenchmark.evaluateWithLlm(
            httpClient = sseClient.httpClient,
            profileName = _uiState.value.profileName,
            nodes = nodes,
            edges = edges,
            memories = activeMemories
        )
        res.onSuccess { saveSimilarityReportSummary(it) }
        return res
    }

    private fun saveSimilarityReportSummary(report: SimilarityRunReport) {
        val stamp = SimpleDateFormat("dd MMM HH:mm", Locale("in", "ID")).format(Date(report.timestamp))
        val modeTag = if (report.mode == "live_llm") "LLM+Graph" else "Offline"
        val label = "${report.overallScorePercent}% ($modeTag • $stamp)"
        asistenPrefs.edit().putString("asisten_kg_last_similarity", label).apply()
        _uiState.update { it.copy(lastSimilarityScoreLabel = label) }
    }

    fun startKenaliAkuSession() {
        startGuidedSession(
            sessionTitle = "Sesi Kenali Aku",
            starterText = "Rem, ayo mulai Sesi Kenali Aku untuk memetakan pola pikir, nilai hidup, kebiasaan, dan tujuan jangka panjangku."
        )
    }

    fun startSkillCreatorSession() {
        startGuidedSession(
            sessionTitle = "Buat Skill Baru",
            starterText = "Rem, ayo buat skill baru untukku.",
            initialActiveSkills = listOf(RemSkillSelector.SKILL_ARCHITECT)
        )
    }

    fun startProactiveCheckInSession() {
        startGuidedSession(
            sessionTitle = "Check-In Bersama Rem",
            starterText = "Rem, akhir-akhir ini perasaanku terasa agak berat dan lelah. Bisa temani aku refleksi sebentar dari catatan Kronikku?"
        )
    }

    fun startKontenHandoffSession(
        item: ContentItemEntity? = null,
        evaluateMode: Boolean = false
    ): Boolean {
        if (_uiState.value.isThinking) {
            showBannerMessage("Tunggu Rem selesai menjawab dulu sebelum membuka sesi baru")
            return false
        }
        val titleSuffix = item?.title?.trim()?.take(36).orEmpty()
        val sessionTitle = when {
            evaluateMode && titleSuffix.isNotEmpty() -> "Evaluasi Konten: $titleSuffix"
            titleSuffix.isNotEmpty() -> "Poles Konten: $titleSuffix"
            evaluateMode -> "Evaluasi KontenKu"
            else -> "Diskusi KontenKu"
        }
        val starterText = when {
            item == null && evaluateMode ->
                "Rem, ayo evaluasi hasil performa kontenku yang sudah tayang dan tentukan apa yang perlu dipertahankan atau diperbaiki."
            item == null ->
                "Rem, ayo diskusi strategi dan ide konten baru untuk KontenKu."
            evaluateMode -> buildString {
                append("Rem, bantu evaluasi hasil konten yang sudah tayang ini:\n")
                append("- ID: ${item.id} | Status: ${ContentStage.fromKey(item.status).label}\n")
                append("- Judul: ${item.title.ifBlank { "(tanpa judul)" }}\n")
                append("- Platform & Format: ${item.platform} / ${item.format}\n")
                append("- Pilar & Tujuan: ${item.pillar.ifBlank { "-" }} | ${ContentFunnel.fromKey(item.funnel).label}\n")
                if (item.hook.isNotBlank()) append("- Pembuka (Hook): ${item.hook.take(240)}\n")
                if (item.targetNote.isNotBlank()) append("- Target: ${item.targetNote.take(240)}\n")
                if (item.actualNote.isNotBlank()) append("- Hasil Aktual: ${item.actualNote.take(300)}\n")
                if (item.learningNote.isNotBlank()) append("- Catatan Pembelajaran: ${item.learningNote.take(300)}\n")
                append("Tolong analisis hasilnya dan beri saran tindak lanjut yang konkret ya.")
            }
            else -> buildString {
                append("Rem, bantu poles dan kembangkan draf konten ini bareng aku:\n")
                append("- ID: ${item.id} | Status: ${ContentStage.fromKey(item.status).label}\n")
                append("- Judul: ${item.title.ifBlank { "(belum ada judul)" }}\n")
                append("- Platform & Format: ${item.platform} / ${item.format}\n")
                append("- Pilar & Tujuan: ${item.pillar.ifBlank { "-" }} | ${ContentFunnel.fromKey(item.funnel).label}\n")
                if (item.hook.isNotBlank()) append("- Pembuka (Hook): ${item.hook.take(240)}\n")
                if (item.body.isNotBlank()) append("- Isi Draf: ${item.body.take(500)}\n")
                if (item.cta.isNotBlank()) append("- CTA: ${item.cta.take(200)}\n")
                if (item.scheduledDate.isNotBlank()) append("- Jadwal: ${item.scheduledDate}\n")
                append("Menurutmu bagian pembuka, alur isi, dan ajakan bertindaknya bisa dibuat lebih tajam seperti apa?")
            }
        }
        return startGuidedSession(
            sessionTitle = sessionTitle,
            starterText = starterText,
            initialActiveSkills = listOf(RemSkillSelector.SKILL_KONTENKU_STRATEGIST)
        )
    }

    suspend fun syncKontenScheduleToDailyOs(item: ContentItemEntity) {
        val persisted = if (item.id > 0L) {
            kontenKuDao.getItemById(item.id) ?: item
        } else {
            val now = System.currentTimeMillis()
            val newId = kontenKuDao.insertItem(item.copy(createdAt = now, updatedAt = now))
            kontenKuDao.getItemById(newId) ?: item.copy(id = newId)
        }
        val cleanDate = persisted.scheduledDate.trim()
        if (cleanDate.isEmpty()) {
            showBannerMessage("KontenKu: Pilih tanggal tayang dulu sebelum kirim ke Daily OS")
            return
        }
        val todoTitle = "Posting ${persisted.platform.ifBlank { "Konten" }}: ${persisted.title.trim().ifBlank { "KontenKu" }}".take(120)
        val existingTodoId = persisted.dailyOsTodoId?.trim()?.takeIf { it.isNotEmpty() }
        val existingTodo = existingTodoId?.let { dailyOsDao.getTodoById(it) }
        if (existingTodo != null) {
            dailyOsDao.upsertTodo(
                existingTodo.copy(
                    title = todoTitle,
                    deadline = cleanDate
                )
            )
            showBannerMessage("Daily OS: Jadwal konten diperbarui ($cleanDate)")
        } else {
            val nextSort = (dailyOsDao.getAllTodos().maxOfOrNull { it.sortOrder } ?: -1) + 1
            val newTodoId = "todo_konten_${persisted.id}_${System.currentTimeMillis()}"
            dailyOsDao.upsertTodo(
                DailyOsTodoEntity(
                    id = newTodoId,
                    title = todoTitle,
                    priority = "soon",
                    deadline = cleanDate,
                    done = false,
                    completedAt = null,
                    subtasksJson = "[]",
                    sortOrder = nextSort
                )
            )
            if (persisted.id > 0L) {
                kontenKuDao.updateItem(
                    persisted.copy(
                        dailyOsTodoId = newTodoId,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            showBannerMessage("Daily OS: Tugas posting ditambahkan ($cleanDate)")
        }
    }

    fun promoteIdekuToKontenKu(idea: IdekuIdeaEntity) {
        if (idea.type != "Idea") return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val cleanPillar = idea.category.trim().takeIf {
                it.isNotBlank() && !it.equals("Personal", ignoreCase = true) && !it.equals("Belanja", ignoreCase = true)
            }.orEmpty()
            val bodyParts = listOfNotNull(
                idea.notes.trim().takeIf { it.isNotEmpty() },
                idea.nextStep.trim().takeIf { it.isNotEmpty() }?.let { "Langkah awal: $it" }
            )
            val entity = ContentItemEntity(
                title = idea.title.trim().ifBlank { "Ide dari IdeKu" },
                platform = "TikTok",
                format = "Video",
                status = ContentStage.IDEA.key,
                pillar = cleanPillar,
                funnel = ContentFunnel.TOFU.key,
                hook = "",
                body = bodyParts.joinToString("\n\n"),
                cta = "",
                origin = "ideku:${idea.id}",
                createdAt = now,
                updatedAt = now
            )
            kontenKuDao.insertItem(entity)
            showBannerMessage("KontenKu: \"${entity.title}\" masuk ke Dapur Konten")
        }
    }

    fun saveLinkkuToHookBank(link: LinkkuLinkEntity) {
        if (link.isPrivate) return
        viewModelScope.launch {
            val cleanTitle = link.title.trim().ifBlank { LinkkuHelpers.extractDomain(link.url) }
            val hook = ContentHookEntity(
                patternType = HookPattern.OTHER.key,
                hookText = cleanTitle,
                sourceUrl = link.url.trim(),
                notes = link.note.trim(),
                createdAt = System.currentTimeMillis()
            )
            kontenKuDao.insertHook(hook)
            showBannerMessage("KontenKu: Disimpan ke Bank Hook")
        }
    }

    private fun startGuidedSession(
        sessionTitle: String,
        starterText: String,
        initialActiveSkills: List<String> = emptyList()
    ): Boolean {
        if (_uiState.value.isThinking) {
            showBannerMessage("Tunggu Rem selesai menjawab dulu sebelum membuka sesi baru")
            return false
        }
        if (!ApiKeyStore.isLlmConfigured(getApplication())) {
            _uiState.update {
                it.copy(errorMessage = "LLM belum diatur. Isi Base URL, Model, & API Key di Setelan.")
            }
            return false
        }
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            audioManager.stop()
            if (_uiState.value.isTemporaryChat) {
                cleanupTemporaryModeState()
            }
            val sid = createSessionWithGreeting(
                title = sessionTitle,
                initialActiveSkills = initialActiveSkills
            )
            lastRegularSessionId = sid
            asistenPrefs.edit().putLong("asisten_current_session_id", sid).apply()
            _activeSessionId.value = sid
            _uiState.update { it.copy(currentSessionId = sid, isTemporaryChat = false, isChatOpen = true) }
            val userMsgId = chatDao.insert(
                ChatMessageEntity(
                    sessionId = sid,
                    role = "user",
                    content = starterText,
                    createdAt = System.currentTimeMillis()
                )
            )
            streamAssistantReply(sessionId = sid, sourceUserMsgId = userMsgId)
        }
        return true
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            userMemoryDao.clearAll()
            userMemoryDao.clearSummaries()
            clearMemoryProfile(showBanner = false)
            showBannerMessage("Semua memori & rangkuman dibersihkan")
        }
    }

    fun resetAssistantData() {
        viewModelScope.launch {
            audioManager.stop()
            chatDao.clearAll()
            chatDao.clearAllSessions()
            userMemoryDao.clearAll()
            userMemoryDao.clearSummaries()
            kgDao.clearAll()
            withContext(Dispatchers.IO) {
                skillFileStore.deleteAll()
                skillDao.deleteAllChunksByOrigin(SkillReferenceOrigin.INTERNAL)
                skillDao.deleteAllSkillsBySource(SkillSourceType.INTERNAL)
                skillRegistry.ensureBuiltinsSeeded()
            }
            chatOrchestrator.lastBehavioralKgSyncAt = 0L
            clearMemoryProfile(showBanner = false)
            _activeSessionId.value = createSessionWithGreeting()
            showBannerMessage("Data Asisten berhasil direset")
        }
    }

    fun resetKronikData() {
        viewModelScope.launch {
            kronikSaveJob?.cancel()
            kronikDao.clearAll()
            showBannerMessage("Data Kronik berhasil direset")
        }
    }

    fun resetLinkkuData() {
        viewModelScope.launch {
            linkkuDao.clearAllLinks()
            linkkuDao.clearAllCategories()
            linkkuPrefs.edit()
                .remove("lk_pin")
                .remove("lk_tags_normal")
                .remove("lk_tags_priv")
                .putBoolean("lk_seeded_cats", true)
                .apply()
            linkkuDao.upsertCategories(LinkkuHelpers.DEFAULT_CATEGORIES)
            refreshLinkkuPrefsIntoState()
            showBannerMessage("Data LinkKu berhasil direset")
        }
    }

    private suspend fun seedCuciMoneyIfNeeded() {
        if (cuciMoneyDao.getAllBooks().isEmpty()) {
            cuciMoneyDao.replaceAllData(
                books = CuciMoneyHelpers.DEFAULT_BOOKS,
                accounts = CuciMoneyHelpers.DEFAULT_ACCOUNTS,
                categories = CuciMoneyHelpers.DEFAULT_CATEGORIES,
                members = CuciMoneyHelpers.DEFAULT_MEMBERS,
                transactions = emptyList(),
                budgets = emptyList(),
                wishlists = emptyList()
            )
        }
    }

    private fun refreshCuciPrefsIntoState() {
        val bookId = cuciPrefs.getLong("cm_book_id", 1L)
        val vis = cuciPrefs.getBoolean("cm_vis", true)
        val collapsed = cuciPrefs.getBoolean("cm_budget_collapsed", false)
        val lastAccRaw = cuciPrefs.getString("cm_last_acc", "{}").orEmpty()
        val lastAccMap = runCatching {
            CuciMoneyHelpers.json.decodeFromString<Map<Long, Long>>(lastAccRaw)
        }.getOrDefault(emptyMap())

        _uiState.update { state ->
            state.copy(
                cuciMoneyState = state.cuciMoneyState.copy(
                    currentBookId = bookId,
                    visibility = vis,
                    budgetCollapsed = collapsed,
                    lastAccByBook = lastAccMap
                )
            )
        }
    }

    fun resetCuciMoneyData() {
        viewModelScope.launch {
            cuciMoneyDao.replaceAllData(
                books = CuciMoneyHelpers.DEFAULT_BOOKS,
                accounts = CuciMoneyHelpers.DEFAULT_ACCOUNTS,
                categories = CuciMoneyHelpers.DEFAULT_CATEGORIES,
                members = CuciMoneyHelpers.DEFAULT_MEMBERS,
                transactions = emptyList(),
                budgets = emptyList(),
                wishlists = emptyList()
            )
            cuciPrefs.edit()
                .putLong("cm_book_id", 1L)
                .putBoolean("cm_vis", true)
                .putBoolean("cm_budget_collapsed", false)
                .putString("cm_last_acc", "{}")
                .apply()
            refreshCuciPrefsIntoState()
            showBannerMessage("Data CuciMoney+ berhasil direset")
        }
    }

    private fun refreshIdekuPrefsIntoState() {
        val catsRaw = idekuPrefs.getString("ik_categories", null)
        val cats = if (!catsRaw.isNullOrBlank()) {
            runCatching { IdekuHelpers.json.decodeFromString<List<String>>(catsRaw) }
                .getOrNull()
                ?.filter { it.isNotBlank() }
                ?.ifEmpty { IdekuHelpers.DEFAULT_CATEGORIES }
                ?: IdekuHelpers.DEFAULT_CATEGORIES
        } else {
            IdekuHelpers.DEFAULT_CATEGORIES
        }
        val modeName = idekuPrefs.getString("ik_view_mode", IdekuViewMode.GROUP.name)
        val viewMode = runCatching { IdekuViewMode.valueOf(modeName ?: IdekuViewMode.GROUP.name) }
            .getOrDefault(IdekuViewMode.GROUP)

        _uiState.update { state ->
            state.copy(
                idekuState = state.idekuState.copy(
                    categories = cats,
                    viewMode = viewMode
                )
            )
        }
    }

    fun resetIdekuData() {
        viewModelScope.launch {
            idekuDao.clearAll()
            idekuPrefs.edit()
                .remove("ik_categories")
                .remove("ik_view_mode")
                .apply()
            refreshIdekuPrefsIntoState()
            showBannerMessage("Data IdeKu berhasil direset")
        }
    }

    private fun refreshDailyOsPrefsIntoState() {
        val dark = dailyOsPrefs.getBoolean("do_dark_theme", false)
        val doneOpen = dailyOsPrefs.getBoolean("do_done_open", true)
        val notifHabit = dailyOsPrefs.getString("do_notif_habit", "07:00") ?: "07:00"
        val notifTodo = dailyOsPrefs.getString("do_notif_todo", "15:00") ?: "15:00"
        val memDate = dailyOsPrefs.getString("do_memory_date", "") ?: ""
        val memRaw = dailyOsPrefs.getString("do_coach_memory", null)
        val mem = if (!memRaw.isNullOrBlank()) {
            runCatching { DailyOsHelpers.json.decodeFromString<DailyOsCoachMemoryDto>(memRaw) }.getOrNull()
        } else null

        _uiState.update { state ->
            state.copy(
                dailyOsState = state.dailyOsState.copy(
                    isDarkTheme = dark,
                    doneSectionOpen = doneOpen,
                    notifHabitTime = notifHabit,
                    notifTodoTime = notifTodo,
                    memoryDate = memDate,
                    coachMemory = mem
                )
            )
        }
    }

    fun resetDailyOsData() {
        viewModelScope.launch {
            dailyOsDao.replaceAllData(emptyList(), emptyList())
            dailyOsPrefs.edit()
                .remove("do_coach_memory")
                .remove("do_memory_date")
                .putBoolean("do_done_open", true)
                .apply()
            refreshDailyOsPrefsIntoState()
            showBannerMessage("Data Daily OS berhasil direset")
        }
    }

    fun resetKontenKuData() {
        viewModelScope.launch {
            kontenKuDao.deleteAllItems()
            kontenKuDao.deleteAllHooks()
            kontenKuDao.deleteAllProfiles()
            showBannerMessage("Data KontenKu berhasil direset")
        }
    }

    fun resetAllEcosystemData() {
        viewModelScope.launch {
            audioManager.stop()
            kronikSaveJob?.cancel()
            dailyOsDao.replaceAllData(emptyList(), emptyList())
            dailyOsPrefs.edit()
                .remove("do_coach_memory")
                .remove("do_memory_date")
                .putBoolean("do_done_open", true)
                .apply()
            idekuDao.clearAll()
            idekuPrefs.edit().remove("ik_categories").remove("ik_view_mode").apply()
            kronikDao.clearAll()
            kontenKuDao.deleteAllItems()
            kontenKuDao.deleteAllHooks()
            kontenKuDao.deleteAllProfiles()
            cuciMoneyDao.replaceAllData(
                books = CuciMoneyHelpers.DEFAULT_BOOKS,
                accounts = CuciMoneyHelpers.DEFAULT_ACCOUNTS,
                categories = CuciMoneyHelpers.DEFAULT_CATEGORIES,
                members = CuciMoneyHelpers.DEFAULT_MEMBERS,
                transactions = emptyList(),
                budgets = emptyList(),
                wishlists = emptyList()
            )
            cuciPrefs.edit()
                .putLong("cm_book_id", 1L)
                .putBoolean("cm_vis", true)
                .putBoolean("cm_budget_collapsed", false)
                .putString("cm_last_acc", "{}")
                .apply()
            linkkuDao.clearAllLinks()
            linkkuDao.clearAllCategories()
            linkkuPrefs.edit()
                .remove("lk_pin")
                .remove("lk_tags_normal")
                .remove("lk_tags_priv")
                .putBoolean("lk_seeded_cats", true)
                .apply()
            linkkuDao.upsertCategories(LinkkuHelpers.DEFAULT_CATEGORIES)
            chatDao.clearAll()
            chatDao.clearAllSessions()
            _uiState.update { it.copy(pendingAttachments = emptyList()) }
            withContext(Dispatchers.IO) {
                ChatAttachmentStorage.deleteAll(getApplication())
                skillFileStore.deleteAll()
                skillDao.deleteAllChunksByOrigin(SkillReferenceOrigin.INTERNAL)
                skillDao.deleteAllSkillsBySource(SkillSourceType.INTERNAL)
                skillRegistry.ensureBuiltinsSeeded()
            }
            userMemoryDao.clearAll()
            userMemoryDao.clearSummaries()
            kgDao.clearAll()
            chatOrchestrator.lastBehavioralKgSyncAt = 0L
            clearMemoryProfile(showBanner = false)
            _activeSessionId.value = createSessionWithGreeting()
            refreshDailyOsPrefsIntoState()
            refreshIdekuPrefsIntoState()
            refreshCuciPrefsIntoState()
            refreshLinkkuPrefsIntoState()
            showBannerMessage("Semua data Asisten Rem berhasil direset")
        }
    }

    suspend fun buildEcosystemZipBytes(): ByteArray {
        val bytes = backupRepository.buildEcosystemZipBytes(updateLocalStamp = true)
        refreshAsistenPrefsIntoState()
        return bytes
    }

    suspend fun importEcosystemZipBytes(
        zipBytes: ByteArray,
        replaceAll: Boolean,
        linkkuPin: String? = null
    ): EcosystemZipImportResult {
        val res = backupRepository.importEcosystemZipBytes(zipBytes, replaceAll, linkkuPin)
        if (res is EcosystemZipImportResult.Success) {
            withContext(Dispatchers.IO) {
                skillRegistry.syncInternalFilesToDb()
            }
            refreshAsistenPrefsIntoState()
            refreshDailyOsPrefsIntoState()
            refreshCuciPrefsIntoState()
            refreshLinkkuPrefsIntoState()
            _activeSessionId.value = res.latestSessionId ?: createSessionWithGreeting()
        }
        return res
    }

    suspend fun connectGoogleDrive(): CloudAuthResult {
        val res = googleDriveClient.authorizeInteractive()
        if (res is CloudAuthResult.Authorized) {
            asistenPrefs.edit()
                .putBoolean(CloudBackupPrefsKeys.PREF_CONNECTED, true)
                .putString(CloudBackupPrefsKeys.PREF_LAST_STATUS, "Terhubung ke Google Drive")
                .apply()
            refreshAsistenPrefsIntoState()
            refreshCloudRemoteInfo()
        }
        return res
    }

    suspend fun handleGoogleDriveAuthIntent(data: Intent?): CloudAuthResult {
        val res = googleDriveClient.extractTokenFromIntent(data)
        if (res is CloudAuthResult.Authorized) {
            asistenPrefs.edit()
                .putBoolean(CloudBackupPrefsKeys.PREF_CONNECTED, true)
                .putString(CloudBackupPrefsKeys.PREF_LAST_STATUS, "Terhubung ke Google Drive")
                .apply()
            refreshAsistenPrefsIntoState()
            refreshCloudRemoteInfo()
        } else if (res is CloudAuthResult.Failure) {
            asistenPrefs.edit()
                .putString(CloudBackupPrefsKeys.PREF_LAST_STATUS, res.message)
                .apply()
            refreshAsistenPrefsIntoState()
        }
        return res
    }

    fun disconnectGoogleDrive() {
        asistenPrefs.edit()
            .putBoolean(CloudBackupPrefsKeys.PREF_CONNECTED, false)
            .putString(CloudBackupPrefsKeys.PREF_LAST_STATUS, "Terputus dari Google Drive")
            .apply()
        _uiState.update { it.copy(cloudState = it.cloudState.copy(remoteBackupInfo = null)) }
        refreshAsistenPrefsIntoState()
    }

    suspend fun refreshCloudRemoteInfo() {
        _uiState.update { it.copy(cloudState = it.cloudState.copy(isSyncing = true)) }
        when (val res = googleDriveClient.getRemoteBackupInfo()) {
            is CloudSyncResult.Success -> {
                _uiState.update {
                    it.copy(
                        cloudState = it.cloudState.copy(
                            connected = true,
                            remoteBackupInfo = res.data,
                            isSyncing = false
                        )
                    )
                }
            }
            CloudSyncResult.NeedsReauth -> {
                asistenPrefs.edit()
                    .putBoolean(CloudBackupPrefsKeys.PREF_CONNECTED, false)
                    .putString(CloudBackupPrefsKeys.PREF_LAST_STATUS, "Perlu hubungkan ulang Google Drive")
                    .apply()
                _uiState.update { it.copy(cloudState = it.cloudState.copy(isSyncing = false)) }
                refreshAsistenPrefsIntoState()
            }
            is CloudSyncResult.Failure -> {
                asistenPrefs.edit()
                    .putString(CloudBackupPrefsKeys.PREF_LAST_STATUS, res.message)
                    .apply()
                _uiState.update { it.copy(cloudState = it.cloudState.copy(isSyncing = false)) }
                refreshAsistenPrefsIntoState()
            }
        }
    }

    suspend fun backupToCloudNow(): String {
        _uiState.update { it.copy(cloudState = it.cloudState.copy(isSyncing = true)) }
        return try {
            val zipBytes = backupRepository.buildEcosystemZipBytes(updateLocalStamp = false)
            val passphrase = ApiKeyStore.getCloudPassphrase(getApplication())
            val (payload, encrypted) = if (passphrase.isNotEmpty()) {
                CloudBackupCrypto.encrypt(zipBytes, passphrase) to true
            } else {
                zipBytes to false
            }

            when (val res = googleDriveClient.uploadBackup(payload, encrypted)) {
                is CloudSyncResult.Success -> {
                    val stamp = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("in", "ID")).format(Date())
                    asistenPrefs.edit()
                        .putBoolean(CloudBackupPrefsKeys.PREF_CONNECTED, true)
                        .putString(CloudBackupPrefsKeys.PREF_LAST_BACKUP, stamp)
                        .putString(CloudBackupPrefsKeys.PREF_LAST_STATUS, "Cadangan terakhir berhasil ($stamp)")
                        .apply()
                    _uiState.update {
                        it.copy(cloudState = it.cloudState.copy(remoteBackupInfo = res.data, isSyncing = false))
                    }
                    refreshAsistenPrefsIntoState()
                    "Cadangan berhasil diunggah ke Google Drive"
                }
                CloudSyncResult.NeedsReauth -> {
                    asistenPrefs.edit()
                        .putBoolean(CloudBackupPrefsKeys.PREF_CONNECTED, false)
                        .putString(CloudBackupPrefsKeys.PREF_LAST_STATUS, "Izin Google Drive habis. Hubungkan ulang.")
                        .apply()
                    _uiState.update { it.copy(cloudState = it.cloudState.copy(isSyncing = false)) }
                    refreshAsistenPrefsIntoState()
                    "Izin Google Drive habis, silakan hubungkan ulang akun"
                }
                is CloudSyncResult.Failure -> {
                    asistenPrefs.edit()
                        .putString(CloudBackupPrefsKeys.PREF_LAST_STATUS, res.message)
                        .apply()
                    _uiState.update { it.copy(cloudState = it.cloudState.copy(isSyncing = false)) }
                    refreshAsistenPrefsIntoState()
                    res.message
                }
            }
        } catch (t: Throwable) {
            val msg = "Gagal membuat cadangan cloud: ${t.message}"
            asistenPrefs.edit().putString(CloudBackupPrefsKeys.PREF_LAST_STATUS, msg).apply()
            _uiState.update { it.copy(cloudState = it.cloudState.copy(isSyncing = false)) }
            refreshAsistenPrefsIntoState()
            msg
        }
    }

    suspend fun prepareCloudRestore(): CloudRestoreFetchResult {
        _uiState.update { it.copy(cloudState = it.cloudState.copy(isSyncing = true)) }
        return try {
            val remoteInfo = when (val infoRes = googleDriveClient.getRemoteBackupInfo()) {
                is CloudSyncResult.Success -> infoRes.data
                CloudSyncResult.NeedsReauth -> {
                    asistenPrefs.edit()
                        .putBoolean(CloudBackupPrefsKeys.PREF_CONNECTED, false)
                        .putString(CloudBackupPrefsKeys.PREF_LAST_STATUS, "Izin Google Drive habis. Hubungkan ulang.")
                        .apply()
                    refreshAsistenPrefsIntoState()
                    return CloudRestoreFetchResult.NeedsReauth
                }
                is CloudSyncResult.Failure -> return CloudRestoreFetchResult.Error(infoRes.message)
            } ?: return CloudRestoreFetchResult.Error("Belum ada file cadangan tersimpan di Google Drive")

            _uiState.update { it.copy(cloudState = it.cloudState.copy(remoteBackupInfo = remoteInfo)) }

            when (val dl = googleDriveClient.downloadBackup(remoteInfo.fileId)) {
                is CloudSyncResult.Success -> {
                    val rawBytes = dl.data
                    if (CloudBackupCrypto.isEncrypted(rawBytes)) {
                        val savedPass = ApiKeyStore.getCloudPassphrase(getApplication())
                        if (savedPass.isNotEmpty()) {
                            val dec = runCatching { CloudBackupCrypto.decrypt(rawBytes, savedPass) }.getOrNull()
                            if (dec != null) {
                                CloudRestoreFetchResult.Ready(dec)
                            } else {
                                CloudRestoreFetchResult.NeedsPassphrase(rawBytes, wrongSavedPassphrase = true)
                            }
                        } else {
                            CloudRestoreFetchResult.NeedsPassphrase(rawBytes, wrongSavedPassphrase = false)
                        }
                    } else {
                        CloudRestoreFetchResult.Ready(rawBytes)
                    }
                }
                CloudSyncResult.NeedsReauth -> CloudRestoreFetchResult.NeedsReauth
                is CloudSyncResult.Failure -> CloudRestoreFetchResult.Error(dl.message)
            }
        } finally {
            _uiState.update { it.copy(cloudState = it.cloudState.copy(isSyncing = false)) }
        }
    }

    fun decryptCloudBytesWithPassphrase(encryptedBytes: ByteArray, passphrase: String): Result<ByteArray> =
        runCatching { CloudBackupCrypto.decrypt(encryptedBytes, passphrase) }

    fun setCloudAutoSchedule(schedule: String, wifiOnly: Boolean) {
        asistenPrefs.edit()
            .putString(CloudBackupPrefsKeys.PREF_AUTO_SCHEDULE, schedule)
            .putBoolean(CloudBackupPrefsKeys.PREF_WIFI_ONLY, wifiOnly)
            .apply()
        refreshAsistenPrefsIntoState()
    }

    fun setCloudPassphrase(passphrase: String) {
        ApiKeyStore.setCloudPassphrase(passphrase, getApplication())
        refreshAsistenPrefsIntoState()
    }

    private fun checkAndRefreshCoachMemoryInBackground() {
        val state = _uiState.value.dailyOsState
        val active = state.habits.filter { !it.archived }
        if (active.isEmpty()) return
        val today = DailyOsHelpers.todayStr()
        val needsUpdate = state.coachMemory == null || state.memoryDate.isBlank() || runCatching {
            ChronoUnit.DAYS.between(LocalDate.parse(state.memoryDate), LocalDate.parse(today)) >= 3L
        }.getOrDefault(true)
        if (!needsUpdate) return

        viewModelScope.launch {
            val stats = DailyOsHelpers.getHabitStats30Days(state.habits, today)
            if (stats.isEmpty()) return@launch
            val statsText = stats.joinToString("\n") { s ->
                "- \"${s.name}\" (${s.category}): ${s.completedCount}/${s.scheduledCount} hari (${s.completionRate}%), streak ${s.currentStreak}h" +
                    if (s.weakDays.isNotEmpty()) ", sering skip di ${s.weakDays.joinToString(", ")}" else ""
            }
            val res = dailyOsAiClient.analyzeCoachMemory(DailyOsHelpers.formatFullDate(today), statsText)
            if (res is DailyOsAiResult.Success) {
                val enriched = res.data.copy(lastUpdated = today, habitCount = stats.size)
                dailyOsPrefs.edit()
                    .putString("do_coach_memory", DailyOsHelpers.json.encodeToString(enriched))
                    .putString("do_memory_date", today)
                    .apply()
                refreshDailyOsPrefsIntoState()
            }
        }
    }

    private fun getIdekuInProgressDtos(): List<DailyOsIdekuIdeaDto> {
        return _uiState.value.idekuState.ideas
            .filter { it.type == "Idea" && it.status == "Proses" }
            .map { DailyOsIdekuIdeaDto(title = it.title, category = it.category, notes = it.notes) }
    }

    fun createDailyOsActions() = DailyOsActions(
        onSaveHabit = { editId, name, category, color, icon, activeDays, subTasks ->
            val existing = editId?.let { dailyOsDao.getHabitById(it) }
            val today = DailyOsHelpers.todayStr()
            val updatedHistoryJson = if (existing != null) {
                val oldSubs = DailyOsHelpers.parseSubTasks(existing.subTasksJson)
                val oldHist = DailyOsHelpers.parseHistory(existing.historyJson)
                val frozen = oldHist.mapValues { (_, list) ->
                    list.map { item ->
                        if (item.text.isNotBlank()) item
                        else {
                            val txt = if (item.id == "main") existing.name else oldSubs.firstOrNull { it.id == item.id }?.text ?: item.id
                            item.copy(text = txt)
                        }
                    }
                }
                DailyOsHelpers.encodeHistory(frozen)
            } else "{}"

            val allHabits = dailyOsDao.getAllHabits()
            val entity = DailyOsHabitEntity(
                id = existing?.id ?: "hab_${System.currentTimeMillis()}",
                name = name.trim(),
                category = category.ifBlank { "General" },
                color = color.ifBlank { "#1A1917" },
                icon = icon.ifBlank { "star" },
                activeDaysJson = DailyOsHelpers.encodeActiveDays(activeDays),
                subTasksJson = DailyOsHelpers.encodeSubTasks(subTasks),
                historyJson = updatedHistoryJson,
                collapsed = existing?.collapsed ?: false,
                archived = existing?.archived ?: false,
                createdAt = existing?.createdAt?.ifBlank { today } ?: today,
                sortOrder = existing?.sortOrder ?: ((allHabits.maxOfOrNull { it.sortOrder } ?: -1) + 1)
            )
            dailyOsDao.upsertHabit(entity)
        },
        onDeleteHabit = { habitId ->
            val existing = dailyOsDao.getHabitById(habitId) ?: return@DailyOsActions
            dailyOsDao.upsertHabit(existing.copy(archived = true))
        },
        onToggleHabitCheck = { habitId, subId ->
            val habit = dailyOsDao.getHabitById(habitId) ?: return@DailyOsActions
            val today = DailyOsHelpers.todayStr()
            if (!DailyOsHelpers.isHabitScheduled(habit, today)) return@DailyOsActions
            val subs = DailyOsHelpers.parseSubTasks(habit.subTasksJson)
            val labelText = if (subId == "main") habit.name else subs.firstOrNull { it.id == subId }?.text ?: subId
            val hist = DailyOsHelpers.parseHistory(habit.historyJson).toMutableMap()
            val todayLogs = hist[today].orEmpty().toMutableList()
            val idx = todayLogs.indexOfFirst { it.id == subId }
            if (idx >= 0) todayLogs.removeAt(idx)
            else todayLogs.add(DailyOsHistoryLog(id = subId, text = labelText, completedAt = Instant.now().toString()))
            hist[today] = todayLogs
            dailyOsDao.upsertHabit(habit.copy(historyJson = DailyOsHelpers.encodeHistory(hist)))
        },
        onToggleHabitCollapse = { habitId ->
            val habit = dailyOsDao.getHabitById(habitId) ?: return@DailyOsActions
            dailyOsDao.upsertHabit(habit.copy(collapsed = !habit.collapsed))
        },
        onMoveHabit = { habitId, delta ->
            val active = dailyOsDao.getAllHabits().filter { !it.archived }.sortedBy { it.sortOrder }
            val idx = active.indexOfFirst { it.id == habitId }
            val target = idx + delta
            if (idx != -1 && target in active.indices) {
                val a = active[idx]
                val b = active[target]
                dailyOsDao.upsertHabits(
                    listOf(
                        a.copy(sortOrder = b.sortOrder),
                        b.copy(sortOrder = a.sortOrder)
                    )
                )
            }
        },
        onSaveTodo = { editId, title, priority, deadline, subtaskTexts ->
            val existing = editId?.let { dailyOsDao.getTodoById(it) }
            val allTodos = dailyOsDao.getAllTodos()
            val existingSubs = existing?.let { DailyOsHelpers.parseTodoSubtasks(it.subtasksJson) }.orEmpty()
            val baseTs = System.currentTimeMillis()
            val subs = subtaskTexts.mapIndexed { i, txt ->
                val prev = existingSubs.firstOrNull { it.text.equals(txt, ignoreCase = true) }
                DailyOsTodoSubtask(
                    id = prev?.id ?: "ts_${baseTs}_$i",
                    text = txt,
                    done = prev?.done ?: false
                )
            }
            val pri = if (priority in listOf("urgent", "soon", "normal")) priority else "normal"
            val entity = DailyOsTodoEntity(
                id = existing?.id ?: "todo_$baseTs",
                title = title.trim(),
                priority = pri,
                deadline = deadline.trim(),
                done = existing?.done ?: false,
                completedAt = existing?.completedAt,
                subtasksJson = DailyOsHelpers.encodeTodoSubtasks(subs),
                sortOrder = existing?.sortOrder ?: ((allTodos.maxOfOrNull { it.sortOrder } ?: -1) + 1)
            )
            dailyOsDao.upsertTodo(entity)
        },
        onToggleTodo = { todoId ->
            val todo = dailyOsDao.getTodoById(todoId) ?: return@DailyOsActions
            val nextDone = !todo.done
            dailyOsDao.upsertTodo(
                todo.copy(
                    done = nextDone,
                    completedAt = if (nextDone) Instant.now().toString() else null
                )
            )
        },
        onToggleTodoSubtask = { todoId, subId ->
            val todo = dailyOsDao.getTodoById(todoId) ?: return@DailyOsActions
            val subs = DailyOsHelpers.parseTodoSubtasks(todo.subtasksJson).map {
                if (it.id == subId) it.copy(done = !it.done) else it
            }
            dailyOsDao.upsertTodo(todo.copy(subtasksJson = DailyOsHelpers.encodeTodoSubtasks(subs)))
        },
        onDeleteTodo = { todoId ->
            dailyOsDao.deleteTodoById(todoId)
        },
        onMoveTodo = { todoId, delta ->
            val targetTodo = dailyOsDao.getTodoById(todoId) ?: return@DailyOsActions
            val scoped = dailyOsDao.getAllTodos()
                .filter { it.done == targetTodo.done && (it.done || it.priority == targetTodo.priority) }
                .sortedBy { it.sortOrder }
            val idx = scoped.indexOfFirst { it.id == todoId }
            val targetIdx = idx + delta
            if (idx != -1 && targetIdx in scoped.indices) {
                val a = scoped[idx]
                val b = scoped[targetIdx]
                dailyOsDao.upsertTodos(
                    listOf(
                        a.copy(sortOrder = b.sortOrder),
                        b.copy(sortOrder = a.sortOrder)
                    )
                )
            }
        },
        onToggleDoneSectionOpen = {
            val next = !_uiState.value.dailyOsState.doneSectionOpen
            dailyOsPrefs.edit().putBoolean("do_done_open", next).apply()
            refreshDailyOsPrefsIntoState()
        },
        onToggleTheme = {
            val next = !_uiState.value.dailyOsState.isDarkTheme
            dailyOsPrefs.edit().putBoolean("do_dark_theme", next).apply()
            refreshDailyOsPrefsIntoState()
        },
        onClearDayHistory = { dateStr ->
            val allHabits = dailyOsDao.getAllHabits()
            var removed = 0
            val changed = mutableListOf<DailyOsHabitEntity>()
            allHabits.forEach { h ->
                val hist = DailyOsHelpers.parseHistory(h.historyJson).toMutableMap()
                val existingCount = hist[dateStr]?.size ?: 0
                if (hist.remove(dateStr) != null) {
                    removed += existingCount
                    changed.add(h.copy(historyJson = DailyOsHelpers.encodeHistory(hist)))
                }
            }
            if (changed.isNotEmpty()) dailyOsDao.upsertHabits(changed)
            removed
        },
        onSaveNotifTimes = { habitTime, todoTime ->
            dailyOsPrefs.edit()
                .putString("do_notif_habit", habitTime.ifBlank { "07:00" })
                .putString("do_notif_todo", todoTime.ifBlank { "15:00" })
                .apply()
            refreshDailyOsPrefsIntoState()
        },
        onGetAiCoach = {
            checkAndRefreshCoachMemoryInBackground()
            val today = DailyOsHelpers.todayStr()
            val habits = dailyOsDao.getAllHabits()
            val todos = dailyOsDao.getAllTodos()
            val activeHabits = habits.filter { !it.archived }
            val habitSummary = if (activeHabits.isEmpty()) "Belum ada habit." else activeHabits.joinToString("\n") { h ->
                val scheduled = DailyOsHelpers.isHabitScheduled(h, today)
                val subs = DailyOsHelpers.parseSubTasks(h.subTasksJson)
                val tc = if (subs.isNotEmpty()) subs.size else 1
                val done = DailyOsHelpers.parseHistory(h.historyJson)[today].orEmpty().size
                val streak = DailyOsHelpers.calculateHabitStreak(h, today)
                val st = when {
                    !scheduled -> "tidak dijadwalkan hari ini"
                    done >= tc -> "SELESAI"
                    done > 0 -> "sebagian ($done/$tc)"
                    else -> "belum"
                }
                "- ${h.name} (${h.category}): $st${if (streak > 0) ", streak $streak hari" else ""}"
            }
            val pendingTodos = todos.filter { !it.done }
            val todoSummary = if (pendingTodos.isEmpty()) "Tidak ada task pending." else pendingTodos.joinToString("\n") { t ->
                val ov = if (DailyOsHelpers.isOverdue(t.deadline, today)) " [OVERDUE]" else ""
                "- [${t.priority}] ${t.title}${if (t.deadline.isNotBlank()) " (${t.deadline})" else ""}$ov"
            }
            dailyOsAiClient.getCoachBriefing(
                todayLabel = DailyOsHelpers.formatFullDate(today),
                habitSummary = habitSummary,
                todoSummary = todoSummary,
                memory = _uiState.value.dailyOsState.coachMemory,
                idekuIdeas = getIdekuInProgressDtos()
            )
        },
        onParseSmartTodo = { input ->
            val today = DailyOsHelpers.todayStr()
            dailyOsAiClient.parseSmartTodo(
                todayLabel = DailyOsHelpers.formatFullDate(today),
                input = input
            )
        },
        onAddParsedTodos = { tasks ->
            val existing = dailyOsDao.getAllTodos()
            var nextSort = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
            val baseTs = System.currentTimeMillis()
            val newTodos = tasks.mapIndexed { idx, t ->
                val subs = t.subtasks.mapIndexed { sIdx, st ->
                    DailyOsTodoSubtask(id = "ts_${baseTs}_${idx}_$sIdx", text = st.trim(), done = false)
                }
                DailyOsTodoEntity(
                    id = "todo_${baseTs}_$idx",
                    title = t.judul.trim(),
                    priority = if (t.priority in listOf("urgent", "soon", "normal")) t.priority else "normal",
                    deadline = t.deadline.trim(),
                    done = false,
                    completedAt = null,
                    subtasksJson = DailyOsHelpers.encodeTodoSubtasks(subs),
                    sortOrder = nextSort++
                )
            }
            if (newTodos.isNotEmpty()) dailyOsDao.upsertTodos(newTodos)
        },
        onGetAiRecommendations = {
            val today = DailyOsHelpers.todayStr()
            val habits = dailyOsDao.getAllHabits()
            val todos = dailyOsDao.getAllTodos()
            val stats = DailyOsHelpers.getHabitStats30Days(habits, today)
            val existingHabitsText = habits.filter { !it.archived }.joinToString(", ") { "${it.name} (${it.category})" }.ifBlank { "Belum ada habit." }
            val habitGapSummary = if (stats.isEmpty()) "Belum ada data habit." else stats.joinToString("\n") { s ->
                "- \"${s.name}\" (${s.category}): ${s.completedCount}/${s.scheduledCount} hari (${s.completionRate}%), streak ${s.currentStreak}h, skip ${s.skipCount}x" +
                    if (s.weakDays.isNotEmpty()) " (sering skip ${s.weakDays.joinToString(", ")})" else ""
            }
            val doneTodosText = todos.filter { it.done }.take(15).joinToString(", ") { it.title }.ifBlank { "Belum ada." }
            val activeTodosText = todos.filter { !it.done }.joinToString("\n") { t ->
                "- [${t.priority}] ${t.title}${if (t.deadline.isNotBlank()) " (deadline ${t.deadline})" else ""}"
            }.ifBlank { "Tidak ada." }
            dailyOsAiClient.getRecommendations(
                todayLabel = DailyOsHelpers.formatFullDate(today),
                existingHabitsText = existingHabitsText,
                habitGapSummary = habitGapSummary,
                doneTodosText = doneTodosText,
                activeTodosText = activeTodosText,
                memory = _uiState.value.dailyOsState.coachMemory,
                idekuIdeas = getIdekuInProgressDtos()
            )
        },
        onAddRecommendedTodos = { tasks ->
            val existing = dailyOsDao.getAllTodos()
            var nextSort = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
            val baseTs = System.currentTimeMillis()
            val newTodos = tasks.mapIndexed { idx, r ->
                DailyOsTodoEntity(
                    id = "todo_${baseTs}_$idx",
                    title = r.judul.trim(),
                    priority = if (r.priority in listOf("urgent", "soon", "normal")) r.priority else "soon",
                    deadline = r.deadline.trim(),
                    done = false,
                    completedAt = null,
                    subtasksJson = "[]",
                    sortOrder = nextSort++
                )
            }
            if (newTodos.isNotEmpty()) dailyOsDao.upsertTodos(newTodos)
        },
        onBuildExportJson = {
            DailyOsHelpers.buildBackupJson(
                habits = dailyOsDao.getAllHabits(),
                todos = dailyOsDao.getAllTodos(),
                coachMemory = _uiState.value.dailyOsState.coachMemory
            )
        },
        onImportJson = { raw ->
            runCatching {
                val (habits, todos, mem) = DailyOsHelpers.parseBackupJson(raw)
                dailyOsDao.replaceAllData(habits, todos)
                if (mem != null) {
                    dailyOsPrefs.edit()
                        .putString("do_coach_memory", DailyOsHelpers.json.encodeToString(mem))
                        .putString("do_memory_date", DailyOsHelpers.todayStr())
                        .apply()
                    refreshDailyOsPrefsIntoState()
                }
                habits.size to todos.size
            }
        },
        onExportCsv = {
            DailyOsHelpers.buildCsvExport(dailyOsDao.getAllHabits())
        },
        onBuildSummaryMarkdown = { kind, offset ->
            DailyOsHelpers.buildSummaryMarkdown(
                habits = dailyOsDao.getAllHabits(),
                todos = dailyOsDao.getAllTodos(),
                kind = kind,
                offset = offset
            )
        },
        onResetAll = {
            dailyOsDao.replaceAllData(emptyList(), emptyList())
            dailyOsPrefs.edit()
                .remove("do_coach_memory")
                .remove("do_memory_date")
                .putBoolean("do_done_open", true)
                .apply()
            refreshDailyOsPrefsIntoState()
        }
    )

    private suspend fun syncIdekuWishlistToCuciMoney(item: IdekuIdeaEntity) =
        RemSessionStore.syncIdekuWishlistToCuciMoney(db, item)

    fun createIdekuActions() = IdekuActions(
        onSaveIdea = { editId, type, title, notes, category, priority, jalur, nextStep, price, image ->
            val existing = if (editId != null) idekuDao.getById(editId) else null
            val id = existing?.id ?: System.currentTimeMillis()
            val entity = IdekuIdeaEntity(
                id = id,
                title = title.trim(),
                notes = notes.trim(),
                category = category.ifBlank { "Personal" },
                jalur = if (type == "Wishlist") "" else jalur.trim(),
                nextStep = existing?.nextStep ?: nextStep.trim(),
                priority = if (priority in IdekuHelpers.PRIORITIES) priority else "Nanti",
                status = existing?.status ?: "Belum",
                type = if (type == "Wishlist") "Wishlist" else "Idea",
                price = if (type == "Wishlist") price.coerceAtLeast(0L) else 0L,
                image = if (type == "Wishlist") image.ifBlank { "bag" } else "bag",
                createdAt = existing?.createdAt ?: id
            )
            idekuDao.upsert(entity)
            if (entity.type == "Wishlist") {
                syncIdekuWishlistToCuciMoney(entity)
            }
        },
        onDeleteIdea = { id ->
            idekuDao.deleteById(id)
        },
        onUpdateStatus = { id, status ->
            val existing = idekuDao.getById(id) ?: return@IdekuActions
            if (status in IdekuHelpers.STATUSES) {
                val updated = existing.copy(status = status)
                idekuDao.upsert(updated)
                if (updated.type == "Wishlist") {
                    syncIdekuWishlistToCuciMoney(updated)
                }
            }
        },
        onSwapFocus = { newId, parkId ->
            val target = idekuDao.getById(newId)
            val parked = idekuDao.getById(parkId)
            if (parked != null) idekuDao.upsert(parked.copy(status = "Parkir"))
            if (target != null) idekuDao.upsert(target.copy(status = "Proses"))
        },
        onUpdatePriority = { id, priority ->
            val existing = idekuDao.getById(id) ?: return@IdekuActions
            if (priority in IdekuHelpers.PRIORITIES) {
                val updated = existing.copy(priority = priority)
                idekuDao.upsert(updated)
                if (updated.type == "Wishlist") {
                    syncIdekuWishlistToCuciMoney(updated)
                }
            }
        },
        onUpdateMeta = { id, jalur, nextStep ->
            val existing = idekuDao.getById(id) ?: return@IdekuActions
            idekuDao.upsert(existing.copy(jalur = jalur.trim(), nextStep = nextStep.trim()))
        },
        onAddCategory = { raw ->
            val clean = raw.trim()
            val cur = _uiState.value.idekuState.categories
            if (clean.isEmpty() || cur.any { it.equals(clean, ignoreCase = true) }) {
                false
            } else {
                val next = cur + clean
                idekuPrefs.edit().putString("ik_categories", IdekuHelpers.json.encodeToString(next)).apply()
                refreshIdekuPrefsIntoState()
                true
            }
        },
        onDeleteCategory = { cat ->
            val cur = _uiState.value.idekuState.categories
            if (cur.size <= 1) {
                false
            } else {
                val next = cur.filterNot { it == cat }
                idekuPrefs.edit().putString("ik_categories", IdekuHelpers.json.encodeToString(next)).apply()
                refreshIdekuPrefsIntoState()
                true
            }
        },
        onSetViewMode = { mode ->
            idekuPrefs.edit().putString("ik_view_mode", mode.name).apply()
            refreshIdekuPrefsIntoState()
        },
        onPerkayaIdea = { item ->
            idekuAiClient.generate(
                title = item.title,
                notes = item.notes,
                category = item.category,
                priority = item.priority,
                mode = "perkaya"
            )
        },
        onBreakdownIdea = { item ->
            idekuAiClient.generate(
                title = item.title,
                notes = item.notes,
                category = item.category,
                priority = item.priority,
                mode = "breakdown"
            )
        },
        onExportJson = {
            IdekuHelpers.buildExportJson(idekuDao.getAll())
        },
        onImportJson = { raw ->
            runCatching {
                val imported = IdekuHelpers.parseImportJson(raw)
                val existingIds = idekuDao.getAll().map { it.id }.toSet()
                val fresh = imported.filter { it.id !in existingIds }
                if (fresh.isNotEmpty()) {
                    idekuDao.upsertAll(fresh)
                    fresh.filter { it.type == "Wishlist" }.forEach { syncIdekuWishlistToCuciMoney(it) }
                }
                fresh.size
            }
        },
        onDeleteAll = {
            idekuDao.clearAll()
        }
    )

    private fun saveLastAccForBook(bookId: Long, accId: Long) {
        RemSessionStore.saveLastAccForBook(cuciPrefs, bookId, accId)
        refreshCuciPrefsIntoState()
    }

    private suspend fun markMatchingIdekuWishlistDone(title: String, wishId: String) =
        RemSessionStore.markMatchingIdekuWishlistDone(db, title, wishId)

    private suspend fun depositToWishlistInternal(
        wishId: String,
        accountId: Long,
        amount: Long,
        bookIdOverride: Long?
    ): String? = RemSessionStore.depositToWishlist(
        cuciPrefs = cuciPrefs,
        db = db,
        wishId = wishId,
        accountId = accountId,
        amount = amount,
        bookIdOverride = bookIdOverride ?: _uiState.value.cuciMoneyState.currentBookId
    )

    private suspend fun withdrawWishlistInternal(
        wishId: String,
        accountId: Long,
        realize: Boolean,
        markDone: Boolean,
        bookIdOverride: Long?
    ): String? = RemSessionStore.withdrawWishlist(
        cuciPrefs = cuciPrefs,
        db = db,
        wishId = wishId,
        accountId = accountId,
        realize = realize,
        markDone = markDone,
        bookIdOverride = bookIdOverride ?: _uiState.value.cuciMoneyState.currentBookId
    )

    fun createCuciMoneyActions() = CuciMoneyActions(
        onToggleVisibility = {
            val next = !_uiState.value.cuciMoneyState.visibility
            cuciPrefs.edit().putBoolean("cm_vis", next).apply()
            refreshCuciPrefsIntoState()
        },
        onSelectBook = { bookId ->
            cuciPrefs.edit().putLong("cm_book_id", bookId).apply()
            refreshCuciPrefsIntoState()
        },
        onCreateBook = { name ->
            val clean = name.trim()
            if (clean.isEmpty()) false
            else {
                cuciMoneyDao.upsertBook(
                    CuciBookEntity(
                        id = CuciMoneyHelpers.generateId(),
                        name = clean,
                        accountIdsJson = "[]"
                    )
                )
                true
            }
        },
        onDeleteBook = { bookId ->
            val books = cuciMoneyDao.getAllBooks()
            val curBookId = _uiState.value.cuciMoneyState.currentBookId
            val bookTrxs = cuciMoneyDao.getTransactionsByBook(bookId)
            when {
                books.size <= 1 -> "Minimal harus ada 1 buku"
                bookId == curBookId -> "Tidak dapat menghapus buku yang sedang aktif"
                bookTrxs.any { it.savingsPot != null } -> "Buku ini memiliki transaksi tabungan wishlist"
                else -> {
                    bookTrxs.forEach { t ->
                        val rev = if (t.direction == "in") -t.amount else t.amount
                        cuciMoneyDao.adjustAccountBalance(t.accountId, rev)
                    }
                    cuciMoneyDao.deleteTransactionsByBook(bookId)
                    cuciMoneyDao.deleteMasterBudgetsByBook(bookId)
                    cuciMoneyDao.deleteBookById(bookId)
                    null
                }
            }
        },
        onToggleBudgetCollapsed = {
            val next = !_uiState.value.cuciMoneyState.budgetCollapsed
            cuciPrefs.edit().putBoolean("cm_budget_collapsed", next).apply()
            refreshCuciPrefsIntoState()
        },
        onSaveTransaction = { editId, type, amount, title, categoryId, accountId, toAccountId, date, memberId ->
            val bookId = _uiState.value.cuciMoneyState.currentBookId
            if (amount <= 0L) return@CuciMoneyActions "Nominal harus lebih dari 0"

            if (editId != null) {
                val oldTrx = cuciMoneyDao.getTransactionById(editId)
                if (oldTrx?.savingsPot != null) {
                    return@CuciMoneyActions "Transaksi tabungan wishlist tidak dapat diedit"
                }
                if (oldTrx != null) {
                    if (oldTrx.transferPair != null) {
                        val pairs = cuciMoneyDao.getTransactionsByPair(oldTrx.transferPair)
                        pairs.forEach { p ->
                            val rev = if (p.direction == "in") -p.amount else p.amount
                            cuciMoneyDao.adjustAccountBalance(p.accountId, rev)
                        }
                        cuciMoneyDao.deleteTransactionsByPair(oldTrx.transferPair)
                    } else {
                        val rev = if (oldTrx.direction == "in") -oldTrx.amount else oldTrx.amount
                        cuciMoneyDao.adjustAccountBalance(oldTrx.accountId, rev)
                        cuciMoneyDao.deleteTransactionById(oldTrx.id)
                    }
                }
            }

            if (type == "transfer") {
                val targetId = toAccountId ?: return@CuciMoneyActions "Pilih akun tujuan"
                if (targetId == accountId) return@CuciMoneyActions "Akun asal dan tujuan tidak boleh sama"
                val pair = CuciMoneyHelpers.buildTransferPair(
                    bookId = bookId,
                    amount = amount,
                    title = title,
                    fromAccountId = accountId,
                    toAccountId = targetId,
                    date = date,
                    memberId = memberId
                )
                cuciMoneyDao.executeTransferPair(pair.outTrx, pair.inTrx)
                saveLastAccForBook(bookId, accountId)
                null
            } else {
                val dir = if (type == "income") "in" else "out"
                val trx = CuciTransactionEntity(
                    id = CuciMoneyHelpers.generateId(),
                    bookId = bookId,
                    title = title,
                    amount = amount,
                    direction = dir,
                    categoryId = categoryId,
                    accountId = accountId,
                    date = date,
                    memberId = memberId,
                    transferPair = null,
                    createdAt = System.currentTimeMillis()
                )
                cuciMoneyDao.upsertTransaction(trx)
                cuciMoneyDao.adjustAccountBalance(accountId, if (dir == "in") amount else -amount)
                saveLastAccForBook(bookId, accountId)
                null
            }
        },
        onDeleteTransaction = { trxId ->
            val trx = cuciMoneyDao.getTransactionById(trxId) ?: return@CuciMoneyActions "Transaksi tidak ditemukan"
            if (trx.savingsPot != null) {
                return@CuciMoneyActions "Transaksi tabungan wishlist hanya dapat dikelola di menu Tabungan"
            }
            if (trx.transferPair != null) {
                val pairs = cuciMoneyDao.getTransactionsByPair(trx.transferPair)
                pairs.forEach { p ->
                    val rev = if (p.direction == "in") -p.amount else p.amount
                    cuciMoneyDao.adjustAccountBalance(p.accountId, rev)
                }
                cuciMoneyDao.deleteTransactionsByPair(trx.transferPair)
            } else {
                val rev = if (trx.direction == "in") -trx.amount else trx.amount
                cuciMoneyDao.adjustAccountBalance(trx.accountId, rev)
                cuciMoneyDao.deleteTransactionById(trx.id)
            }
            null
        },
        onSaveAccount = { editId, name, type, icon, balance, notes, useInBook, includeAsset ->
            if (name.isBlank()) return@CuciMoneyActions "Nama akun wajib diisi"
            val activeBookId = _uiState.value.cuciMoneyState.currentBookId
            val existing = editId?.let { cuciMoneyDao.getAccountById(it) }
            val accId = existing?.id ?: CuciMoneyHelpers.generateId()
            cuciMoneyDao.upsertAccount(
                CuciAccountEntity(
                    id = accId,
                    name = name.trim(),
                    type = type,
                    icon = icon,
                    balance = balance,
                    notes = notes.trim(),
                    useInBook = useInBook,
                    includeAsset = includeAsset,
                    isSavings = existing?.isSavings ?: false
                )
            )
            val activeBook = cuciMoneyDao.getBookById(activeBookId)
            if (activeBook != null) {
                val ids = CuciMoneyHelpers.parseAccountIds(activeBook.accountIdsJson).toMutableList()
                if (useInBook && accId !in ids) ids.add(accId)
                else if (!useInBook) ids.removeAll { it == accId }
                cuciMoneyDao.upsertBook(activeBook.copy(accountIdsJson = CuciMoneyHelpers.encodeAccountIds(ids)))
            }
            null
        },
        onDeleteAccount = { accId ->
            val books = cuciMoneyDao.getAllBooks()
            books.forEach { b ->
                val ids = CuciMoneyHelpers.parseAccountIds(b.accountIdsJson)
                if (accId in ids) {
                    cuciMoneyDao.upsertBook(b.copy(accountIdsJson = CuciMoneyHelpers.encodeAccountIds(ids.filter { it != accId })))
                }
            }
            cuciMoneyDao.deleteAccountById(accId)
        },
        onSaveCategory = { editId, name, emoji, type ->
            val clean = name.trim()
            if (clean.isEmpty()) return@CuciMoneyActions null
            val existing = editId?.let { cuciMoneyDao.getCategoryById(it) }
            val id = existing?.id ?: CuciMoneyHelpers.generateId()
            val sortOrder = existing?.sortOrder ?: cuciMoneyDao.getAllCategories().size
            cuciMoneyDao.upsertCategory(
                CuciCategoryEntity(
                    id = id,
                    name = clean,
                    type = existing?.type ?: type,
                    emoji = emoji.ifBlank { "📌" },
                    sortOrder = sortOrder
                )
            )
            id
        },
        onDeleteCategory = { catId ->
            cuciMoneyDao.deleteCategoryById(catId)
        },
        onMoveCategory = { id, delta, filterType ->
            val all = cuciMoneyDao.getAllCategories().sortedBy { it.sortOrder }.toMutableList()
            val filtered = all.filter { it.type == filterType || it.type == "both" }
            val posInFiltered = filtered.indexOfFirst { it.id == id }
            val targetPos = posInFiltered + delta
            if (posInFiltered != -1 && targetPos in filtered.indices) {
                val a = filtered[posInFiltered]
                val b = filtered[targetPos]
                cuciMoneyDao.upsertCategories(
                    listOf(
                        a.copy(sortOrder = b.sortOrder),
                        b.copy(sortOrder = a.sortOrder)
                    )
                )
            }
        },
        onSaveMember = { editId, name, emoji ->
            val clean = name.trim()
            if (clean.isNotEmpty()) {
                val existing = editId?.let { cuciMoneyDao.getMemberById(it) }
                val id = existing?.id ?: "m_${CuciMoneyHelpers.generateId()}"
                val sortOrder = existing?.sortOrder ?: cuciMoneyDao.getAllMembers().size
                cuciMoneyDao.upsertMember(
                    CuciMemberEntity(
                        id = id,
                        name = clean,
                        emoji = emoji.ifBlank { "😄" },
                        sortOrder = sortOrder
                    )
                )
            }
        },
        onDeleteMember = { memberId ->
            if (memberId != "m1") {
                cuciMoneyDao.deleteMemberById(memberId)
            }
        },
        onMoveMember = { id, delta ->
            val all = cuciMoneyDao.getAllMembers().sortedBy { it.sortOrder }
            val idx = all.indexOfFirst { it.id == id }
            val target = idx + delta
            if (idx != -1 && target in all.indices) {
                val a = all[idx]
                val b = all[target]
                cuciMoneyDao.upsertMembers(
                    listOf(
                        a.copy(sortOrder = b.sortOrder),
                        b.copy(sortOrder = a.sortOrder)
                    )
                )
            }
        },
        onSaveMasterBudget = { month, year, limitAmount, startDate, endDate, note ->
            if (limitAmount <= 0L) return@CuciMoneyActions "Nominal budget harus lebih dari 0"
            val bookId = _uiState.value.cuciMoneyState.currentBookId
            val existing = cuciMoneyDao.getAllMasterBudgets().firstOrNull {
                it.bookId == bookId && it.month == month && it.year == year
            }
            cuciMoneyDao.upsertMasterBudget(
                CuciMasterBudgetEntity(
                    id = existing?.id ?: CuciMoneyHelpers.generateId(),
                    bookId = bookId,
                    month = month,
                    year = year,
                    limitAmount = limitAmount,
                    startDate = startDate,
                    endDate = endDate,
                    note = note
                )
            )
            null
        },
        onDeleteMasterBudget = { month, year ->
            val bookId = _uiState.value.cuciMoneyState.currentBookId
            val existing = cuciMoneyDao.getAllMasterBudgets().firstOrNull {
                it.bookId == bookId && it.month == month && it.year == year
            }
            if (existing != null) cuciMoneyDao.deleteMasterBudgetById(existing.id)
        },
        onSaveWishlist = { editId, title, price, priority, image ->
            val existing = editId?.let { cuciMoneyDao.getWishlistById(it) }
            val id = existing?.id ?: "wish_${CuciMoneyHelpers.generateId()}"
            cuciMoneyDao.upsertWishlist(
                CuciWishlistEntity(
                    id = id,
                    title = title.trim(),
                    price = price,
                    priority = priority,
                    image = image,
                    status = existing?.status ?: "Belum",
                    saved = existing?.saved ?: 0L,
                    realizedAt = existing?.realizedAt,
                    realizedAmount = existing?.realizedAmount ?: 0L,
                    historyJson = existing?.historyJson ?: "[]",
                    createdAt = existing?.createdAt ?: System.currentTimeMillis()
                )
            )
        },
        onDeleteWishlist = { wishId ->
            val wish = cuciMoneyDao.getWishlistById(wishId) ?: return@CuciMoneyActions "Wishlist tidak ditemukan"
            if (wish.saved > 0L) {
                return@CuciMoneyActions "Kembalikan saldo tabungan terlebih dahulu sebelum menghapus"
            }
            cuciMoneyDao.deleteWishlistById(wishId)
            null
        },
        onDepositWishlist = { wishId, accountId, amount ->
            depositToWishlistInternal(wishId, accountId, amount, null)
        },
        onWithdrawWishlist = { wishId, accountId, realize, markDone ->
            withdrawWishlistInternal(wishId, accountId, realize, markDone, null)
        },
        onExportCsv = {
            val state = _uiState.value.cuciMoneyState
            val bookTrx = state.transactions.filter { it.bookId == state.currentBookId }
            CuciMoneyHelpers.buildCsvExport(bookTrx, state.categories, state.accounts)
        },
        onExportBackupJson = {
            CuciMoneyHelpers.buildBackupJson(_uiState.value.cuciMoneyState)
        },
        onImportBackupJson = { raw ->
            runCatching {
                val wrapper = CuciMoneyHelpers.parseBackupJson(raw)
                val books = wrapper.db.books.map {
                    CuciBookEntity(it.id, it.name, CuciMoneyHelpers.encodeAccountIds(it.accountIds))
                }.ifEmpty { CuciMoneyHelpers.DEFAULT_BOOKS }
                val accounts = wrapper.db.accounts.map {
                    CuciAccountEntity(it.id, it.name, it.type, it.icon, it.balance, it.notes, it.useInBook, it.includeAsset, it.isSavings)
                }.ifEmpty { CuciMoneyHelpers.DEFAULT_ACCOUNTS }
                val categories = wrapper.db.categories.mapIndexed { idx, c ->
                    CuciCategoryEntity(c.id, c.name, c.type, c.emoji, idx)
                }.ifEmpty { CuciMoneyHelpers.DEFAULT_CATEGORIES }
                val members = wrapper.db.members.mapIndexed { idx, m ->
                    CuciMemberEntity(m.id, m.name, m.emoji, idx)
                }.ifEmpty { CuciMoneyHelpers.DEFAULT_MEMBERS }
                val transactions = wrapper.db.transactions.map {
                    CuciTransactionEntity(it.id, it.bookId, it.title, it.amount, it.direction, it.categoryId, it.accountId, it.date, it.memberId, it.transferPair, it.savingsPot, it.createdAt)
                }
                val budgets = wrapper.masterBudgets.map {
                    CuciMasterBudgetEntity(it.id, it.bookId, it.month, it.year, it.limit, it.startDate, it.endDate, it.note)
                }
                val wishlists = wrapper.savings.pots.values.map { p ->
                    CuciWishlistEntity(
                        id = p.wishId.ifBlank { "wish_${CuciMoneyHelpers.generateId()}" },
                        title = p.snap?.title ?: "Wishlist",
                        price = p.snap?.price ?: 0L,
                        priority = "Nanti",
                        image = p.snap?.image ?: "bag",
                        status = if (p.realizedAt != null) "Selesai" else "Belum",
                        saved = p.saved,
                        realizedAt = p.realizedAt,
                        realizedAmount = p.realizedAmount,
                        historyJson = CuciMoneyHelpers.encodeWishlistHistory(p.history)
                    )
                }
                cuciMoneyDao.replaceAllData(books, accounts, categories, members, transactions, budgets, wishlists)
                cuciPrefs.edit().putLong("cm_book_id", books.first().id).apply()
                refreshCuciPrefsIntoState()
                transactions.size
            }
        },
        onResetAllData = {
            resetCuciMoneyData()
        }
    )

    private fun refreshLinkkuPrefsIntoState() {
        val hasPin = !linkkuPrefs.getString("lk_pin", null).isNullOrBlank()
        val extraNormal = LinkkuHelpers.parseTags(linkkuPrefs.getString("lk_tags_normal", "[]").orEmpty())
        val extraPriv = LinkkuHelpers.parseTags(linkkuPrefs.getString("lk_tags_priv", "[]").orEmpty())
        _uiState.update { state ->
            state.copy(
                linkkuState = state.linkkuState.copy(
                    hasPin = hasPin,
                    extraTagsNormal = extraNormal,
                    extraTagsPriv = extraPriv
                )
            )
        }
    }

    fun createLinkkuActions() = LinkkuActions(
        onSaveLink = { editId, url, title, note, catId, tags, isPrivate ->
            val domain = LinkkuHelpers.extractDomain(url)
            val resolvedTitle = title.ifBlank { domain }
            val existing = if (editId != null) linkkuDao.getById(editId) else null
            val initialThumb = existing?.thumb?.takeIf { it.isNotBlank() } ?: LinkkuHelpers.youtubeThumb(url)
            val id = existing?.id ?: LinkkuHelpers.generateId()
            val entity = LinkkuLinkEntity(
                id = id,
                url = url,
                title = resolvedTitle,
                note = note,
                cat = if (isPrivate) "" else catId,
                pcat = if (isPrivate) catId else "",
                tagsJson = LinkkuHelpers.encodeTags(tags),
                isPrivate = isPrivate,
                thumb = initialThumb,
                ts = existing?.ts ?: System.currentTimeMillis()
            )
            linkkuDao.upsertLink(entity)
            if (existing == null) {
                viewModelScope.launch {
                    val meta = linkkuMetaClient.fetchMetadata(url)
                    val cur = linkkuDao.getById(id) ?: return@launch
                    val updatedTitle = if (title.isBlank() && meta.title.isNotBlank()) meta.title else cur.title
                    val updatedThumb = meta.thumb.ifBlank { cur.thumb }
                    if (updatedTitle != cur.title || updatedThumb != cur.thumb) {
                        linkkuDao.upsertLink(cur.copy(title = updatedTitle, thumb = updatedThumb))
                    }
                }
            }
        },
        onDeleteLink = { id ->
            viewModelScope.launch { linkkuDao.deleteLinkById(id) }
        },
        onAddCategory = { name, isPrivate ->
            val slug = name.trim().lowercase().replace(Regex("\\s+"), "-")
            val prefix = if (isPrivate) "pc-" else ""
            val id = "$prefix$slug-${LinkkuHelpers.generateId().take(4)}"
            val count = linkkuDao.getAllCategories().count { it.isPrivate == isPrivate }
            linkkuDao.upsertCategory(
                LinkkuCategoryEntity(
                    id = id,
                    name = name.trim(),
                    isPrivate = isPrivate,
                    sortOrder = count
                )
            )
        },
        onDeleteCategory = { id, isPrivate ->
            viewModelScope.launch {
                linkkuDao.deleteCategoryById(id)
                if (isPrivate) linkkuDao.clearCategoryFromPrivateLinks(id)
                else linkkuDao.clearCategoryFromPublicLinks(id)
            }
        },
        onAddExtraTag = { tag, isPrivate ->
            val clean = tag.trim()
            if (clean.isNotEmpty()) {
                val key = if (isPrivate) "lk_tags_priv" else "lk_tags_normal"
                val cur = LinkkuHelpers.parseTags(linkkuPrefs.getString(key, "[]").orEmpty())
                if (clean !in cur) {
                    linkkuPrefs.edit().putString(key, LinkkuHelpers.encodeTags(cur + clean)).apply()
                    refreshLinkkuPrefsIntoState()
                }
            }
        },
        onDeleteTagGlobally = { tag, isPrivate ->
            viewModelScope.launch {
                val key = if (isPrivate) "lk_tags_priv" else "lk_tags_normal"
                val curExtra = LinkkuHelpers.parseTags(linkkuPrefs.getString(key, "[]").orEmpty())
                linkkuPrefs.edit().putString(key, LinkkuHelpers.encodeTags(curExtra.filter { it != tag })).apply()
                val updatedLinks = linkkuDao.getAllLinks()
                    .filter { it.isPrivate == isPrivate }
                    .mapNotNull { link ->
                        val tags = LinkkuHelpers.parseTags(link.tagsJson)
                        if (tag in tags) link.copy(tagsJson = LinkkuHelpers.encodeTags(tags.filter { it != tag }))
                        else null
                    }
                if (updatedLinks.isNotEmpty()) linkkuDao.upsertLinks(updatedLinks)
                refreshLinkkuPrefsIntoState()
            }
        },
        onFetchMeta = { url -> linkkuMetaClient.fetchMetadata(url) },
        onLoadBitmap = { url -> linkkuMetaClient.loadBitmap(url) },
        onVerifyPin = { pin ->
            val savedHash = linkkuPrefs.getString("lk_pin", null)
            !savedHash.isNullOrBlank() && LinkkuCrypto.hashPin(pin) == savedHash
        },
        onSetPin = { newPin ->
            val hash = LinkkuCrypto.hashPin(newPin)
            linkkuPrefs.edit().putString("lk_pin", hash).apply()
            refreshLinkkuPrefsIntoState()
        },
        onExportJson = {
            LinkkuHelpers.buildExportJson(
                links = linkkuDao.getAllLinks(),
                categories = linkkuDao.getAllCategories(),
                pinHash = linkkuPrefs.getString("lk_pin", null)
            )
        },
        onImportJson = { raw, rawPin ->
            runCatching {
                val wrapper = LinkkuHelpers.json.decodeFromString<LinkkuBackupWrapperDto>(raw)
                val pubDtos = wrapper.L.ifEmpty { wrapper.links }
                val hasPrivate = !wrapper.ep.isNullOrBlank()
                if (hasPrivate && rawPin.isNullOrBlank()) {
                    return@runCatching LinkkuImportResult.NeedsPin(raw)
                }

                var incomingLinks = pubDtos.map { it.toEntity() }
                var incomingPrivCats = wrapper.PC.map {
                    LinkkuCategoryEntity(id = it.id, name = it.n, isPrivate = true)
                }

                if (hasPrivate && !rawPin.isNullOrBlank()) {
                    val pinHash = LinkkuCrypto.hashPin(rawPin)
                    val decJson = LinkkuCrypto.decryptPrivatePayload(wrapper.ep!!, pinHash)
                    val privPayload = LinkkuHelpers.json.decodeFromString<LinkkuEncryptedPrivatePayloadDto>(decJson)
                    incomingLinks = incomingLinks + privPayload.links.map { it.toEntity() }
                    incomingPrivCats = privPayload.cats.map {
                        LinkkuCategoryEntity(id = it.id, name = it.n, isPrivate = true)
                    }
                    linkkuPrefs.edit().putString("lk_pin", pinHash).apply()
                    refreshLinkkuPrefsIntoState()
                }

                val existingLinkIds = linkkuDao.getAllLinks().map { it.id }.toSet()
                val newLinks = incomingLinks.filter { it.id !in existingLinkIds }
                if (newLinks.isNotEmpty()) linkkuDao.upsertLinks(newLinks)

                val existingCatIds = linkkuDao.getAllCategories().map { it.id }.toSet()
                val pubCats = wrapper.C.ifEmpty { wrapper.cats }
                    .map { LinkkuCategoryEntity(id = it.id, name = it.n, isPrivate = false) }
                val newCats = (pubCats + incomingPrivCats).filter { it.id.isNotBlank() && it.id !in existingCatIds }
                if (newCats.isNotEmpty()) linkkuDao.upsertCategories(newCats)

                LinkkuImportResult.Success(newLinks.size)
            }.getOrElse { err ->
                LinkkuImportResult.Error("Gagal decrypt atau format JSON tidak valid: ${err.message}")
            }
        },
        onResetLinkku = ::resetLinkkuData
    )

    fun dismissKronikBanner() {
        _uiState.update { it.copy(kronikBannerMessage = null) }
    }

    fun consumeOpenApp() {
        _uiState.update { it.copy(pendingOpenApp = null) }
    }

    fun createKronikActions() = KronikActions(
        onCreateEntry = {
            val now = KronikHelpers.nowIsoStr()
            val entry = KronikEntryEntity(
                id = KronikHelpers.generateId(),
                date = KronikHelpers.todayDateStr(),
                title = "",
                content = "",
                sortOrder = 0,
                source = "manual",
                createdAt = now,
                updatedAt = now
            )
            kronikDao.upsert(entry)
            entry
        },
        onUpdateEntry = { id, title, content, date ->
            kronikSaveJob?.cancel()
            kronikSaveJob = viewModelScope.launch {
                if (date == null) delay(450L)
                val existing = kronikDao.getById(id) ?: return@launch
                kronikDao.upsert(
                    existing.copy(
                        title = title ?: existing.title,
                        content = content ?: existing.content,
                        date = date ?: existing.date,
                        updatedAt = KronikHelpers.nowIsoStr()
                    )
                )
            }
        },
        onFlushEntry = { id, title, content, date ->
            kronikSaveJob?.cancel()
            viewModelScope.launch {
                val existing = kronikDao.getById(id) ?: return@launch
                if (existing.title != title || existing.content != content || existing.date != date) {
                    kronikDao.upsert(
                        existing.copy(
                            title = title,
                            content = content,
                            date = date,
                            updatedAt = KronikHelpers.nowIsoStr()
                        )
                    )
                }
            }
        },
        onTogglePin = { id ->
            viewModelScope.launch {
                val existing = kronikDao.getById(id) ?: return@launch
                kronikDao.upsert(
                    existing.copy(
                        pinned = !existing.pinned,
                        updatedAt = KronikHelpers.nowIsoStr()
                    )
                )
            }
        },
        onArchiveEntry = { id ->
            viewModelScope.launch {
                val now = KronikHelpers.nowIsoStr()
                kronikDao.archiveById(id = id, archivedAt = now, updatedAt = now)
            }
        },
        onDeleteEntries = { ids ->
            if (ids.isNotEmpty()) {
                viewModelScope.launch {
                    kronikDao.deleteByIds(ids.toList())
                }
            }
        },
        onSetMood = { id, mood ->
            viewModelScope.launch {
                val existing = kronikDao.getById(id) ?: return@launch
                kronikDao.upsert(
                    existing.copy(
                        moodStatus = mood?.status,
                        moodSvgKey = mood?.svgKey,
                        updatedAt = KronikHelpers.nowIsoStr()
                    )
                )
            }
        },
        onDetectMoodAi = { text -> kronikMoodClient.detectMood(text) },
        onExportJson = {
            KronikHelpers.buildExportJson(kronikDao.getAllEntries())
        },
        onImportJson = { raw ->
            val imported = KronikHelpers.parseImportEntries(raw)
            val existingIds = kronikDao.getAllEntries().map { it.id }.toSet()
            val fresh = imported.filter { it.id !in existingIds }
            if (fresh.isNotEmpty()) {
                kronikDao.upsertAll(fresh)
            }
            fresh.size
        },
        onResetKronik = ::resetKronikData
    )

    fun createKontenKuActions() = KontenKuActions(
        onSaveItem = { item ->
            val now = System.currentTimeMillis()
            val cleanPlatform = item.platform.trim().ifBlank { "TikTok" }
            val cleanFormat = item.format.trim().ifBlank {
                KontenKuHelpers.PLATFORM_FORMATS[cleanPlatform]?.firstOrNull() ?: "Video"
            }
            val cleanTitle = item.title.trim()
            val normalized = item.copy(
                title = cleanTitle.ifBlank { item.hook.trim().take(48).ifBlank { "Draf Konten" } },
                platform = cleanPlatform,
                format = cleanFormat,
                status = ContentStage.fromKey(item.status).key,
                pillar = item.pillar.trim(),
                funnel = ContentFunnel.fromKey(item.funnel).key,
                hook = item.hook.trim(),
                body = item.body.trim(),
                cta = item.cta.trim(),
                scheduledDate = item.scheduledDate.trim(),
                targetNote = item.targetNote.trim(),
                actualNote = item.actualNote.trim(),
                learningNote = item.learningNote.trim(),
                origin = item.origin.trim().ifBlank { "manual" },
                createdAt = if (item.id <= 0L) now else item.createdAt,
                updatedAt = now
            )
            if (normalized.id > 0L) {
                kontenKuDao.updateItem(normalized)
                normalized.id
            } else {
                kontenKuDao.insertItem(normalized)
            }
        },
        onDeleteItem = { id ->
            kontenKuDao.deleteItemById(id)
        },
        onUpdateItemStage = { id, stage ->
            val existing = kontenKuDao.getItemById(id) ?: return@KontenKuActions
            kontenKuDao.updateItem(
                existing.copy(
                    status = stage.key,
                    updatedAt = System.currentTimeMillis()
                )
            )
        },
        onUpdateItemSchedule = { id, scheduledDate ->
            val existing = kontenKuDao.getItemById(id) ?: return@KontenKuActions
            kontenKuDao.updateItem(
                existing.copy(
                    scheduledDate = scheduledDate.trim(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        },
        onSaveProfile = { profile ->
            val now = System.currentTimeMillis()
            val cleanPillars = KontenKuHelpers.decodePillars(profile.pillarsJson)
            val cleanPersonas = KontenKuHelpers.decodePersonas(profile.personasJson)
                .mapIndexedNotNull { idx, p ->
                    val name = p.name.trim()
                    if (name.isEmpty()) null
                    else ContentPersonaDto(
                        id = p.id.trim().ifBlank { "persona_${idx}_$now" },
                        name = name,
                        ageRange = p.ageRange.trim(),
                        painPoints = p.painPoints.map { it.trim() }.filter { it.isNotEmpty() },
                        favoriteWords = p.favoriteWords.trim()
                    )
                }
            val cleanCtas = KontenKuHelpers.decodeCtas(profile.ctaTemplatesJson)
                .mapIndexedNotNull { idx, c ->
                    val label = c.label.trim()
                    val text = c.text.trim()
                    if (label.isEmpty() && text.isEmpty()) null
                    else ContentCtaTemplateDto(
                        id = c.id.trim().ifBlank { "cta_${idx}_$now" },
                        label = label.ifBlank { text.take(28) },
                        funnel = ContentFunnel.fromKey(c.funnel).key,
                        text = text
                    )
                }
            val cleanReviews = KontenKuHelpers.decodeReviews(profile.reviewsJson)
                .mapNotNull { r ->
                    val summary = r.summary.trim()
                    val kept = r.kept.map { it.trim() }.filter { it.isNotEmpty() }
                    val stopped = r.stopped.map { it.trim() }.filter { it.isNotEmpty() }
                    val iterate = r.iterate.map { it.trim() }.filter { it.isNotEmpty() }
                    if (summary.isEmpty() && kept.isEmpty() && stopped.isEmpty() && iterate.isEmpty()) null
                    else ContentReviewEntryDto(
                        date = r.date.trim().ifBlank { LocalDate.now().toString() },
                        kept = kept,
                        stopped = stopped,
                        iterate = iterate,
                        summary = summary
                    )
                }
            kontenKuDao.upsertProfile(
                ContentProfileEntity(
                    id = 1L,
                    audienceSummary = profile.audienceSummary.trim(),
                    brandTone = profile.brandTone.trim(),
                    guardrails = profile.guardrails.trim(),
                    pillarsJson = KontenKuHelpers.encodePillars(cleanPillars),
                    personasJson = KontenKuHelpers.encodePersonas(cleanPersonas),
                    ctaTemplatesJson = KontenKuHelpers.encodeCtas(cleanCtas),
                    reviewsJson = KontenKuHelpers.encodeReviews(cleanReviews),
                    updatedAt = now
                )
            )
        },
        onSaveHook = { hook ->
            val cleanText = hook.hookText.trim()
            if (cleanText.isEmpty()) return@KontenKuActions 0L
            val now = System.currentTimeMillis()
            kontenKuDao.insertHook(
                hook.copy(
                    patternType = HookPattern.fromKey(hook.patternType).key,
                    hookText = cleanText,
                    sourceUrl = hook.sourceUrl.trim(),
                    notes = hook.notes.trim(),
                    createdAt = if (hook.id <= 0L) now else hook.createdAt
                )
            )
        },
        onDeleteHook = { id ->
            kontenKuDao.deleteHookById(id)
        },
        onSyncToDailyOs = { item ->
            syncKontenScheduleToDailyOs(item)
        },
        onStartHandoff = { item, evaluateMode ->
            startKontenHandoffSession(item, evaluateMode)
        }
    )

    suspend fun generateKontenHookVariations(item: ContentItemEntity): Result<List<HookVariationOption>> {
        return kontenKuAiClient.generateHookVariations(item, _uiState.value.kontenKuState.profile)
    }

    suspend fun repurposeKontenContent(
        item: ContentItemEntity,
        targetPlatform: String,
        targetFormat: String
    ): Result<RepurposeDraftResult> {
        return kontenKuAiClient.repurposeContent(
            item = item,
            targetPlatform = targetPlatform,
            targetFormat = targetFormat,
            profile = _uiState.value.kontenKuState.profile
        )
    }

    suspend fun planKontenWeeklySchedule(
        unscheduled: List<ContentItemEntity>,
        weekStartDate: String
    ): Result<List<PlannedScheduleSuggestion>> {
        return kontenKuAiClient.planWeeklySchedule(
            unscheduled = unscheduled,
            weekStartDate = weekStartDate,
            profile = _uiState.value.kontenKuState.profile
        )
    }

    suspend fun suggestKontenPillars(nicheHint: String): Result<List<String>> {
        return kontenKuAiClient.suggestPillars(nicheHint, _uiState.value.kontenKuState.profile)
    }

    fun setForegroundActive(active: Boolean) {
        isForeground = active
        val inCall = _uiState.value.isCallModeActive
        syncStageActive()
        if (!active) {
            idleTimerJob?.cancel()
            idleTimerJob = null
            hideIdleBubble()
            if (!inCall) {
                audioManager.stop()
            }
        } else {
            if (isAsistenTabActive && !inCall && !_uiState.value.isStageHidden) {
                resetIdleTimer()
            }
            if (!_uiState.value.isTemporaryChat && !_uiState.value.isThinking) {
                viewModelScope.launch {
                    val resolved = RemSessionStore.resolveOrCreateActiveSessionId(
                        asistenPrefs = asistenPrefs,
                        chatDao = chatDao,
                        profileName = _uiState.value.profileName
                    )
                    if (!_uiState.value.isTemporaryChat && resolved != _activeSessionId.value) {
                        _activeSessionId.value = resolved
                        _uiState.update { it.copy(currentSessionId = resolved) }
                    }
                }
            }
        }
    }

    fun setAsistenTabActive(active: Boolean) {
        isAsistenTabActive = active
        val inCall = _uiState.value.isCallModeActive
        syncStageActive()
        if (active && !inCall && !_uiState.value.isStageHidden && _uiState.value.modelError == "renderer_gone") {
            retryModel()
        }
        if (!active) {
            idleTimerJob?.cancel()
            idleTimerJob = null
            hideIdleBubble()
            if (!inCall) {
                audioManager.stop()
            }
        } else if (isForeground && !inCall && !_uiState.value.isStageHidden) {
            resetIdleTimer()
        }
    }

    fun startCallMode() {
        if (RemCallCoordinator.isCallActive()) return
        cancelGeneration()
        idleTimerJob?.cancel()
        idleTimerJob = null
        hideIdleBubble()
        stageController.setActive(false)

        val st = _uiState.value
        val tempDelegate = if (st.isTemporaryChat) {
            object : TemporaryCallDelegate {
                override fun getSnapshot(): OrchestratorSnapshot = buildOrchestratorSnapshot()
                override fun getHistoryMessages(): List<ChatMessageEntity> = _temporaryMessages.value
                override fun appendUserMessage(message: ChatMessageEntity) {
                    val withLocalId = message.copy(id = nextTempMsgId.getAndDecrement())
                    _temporaryMessages.update { it + withLocalId }
                }
                override fun appendAssistantMessage(message: ChatMessageEntity) {
                    val withLocalId = message.copy(id = nextTempMsgId.getAndDecrement())
                    _temporaryMessages.update { it + withLocalId }
                }
                override fun updateActiveSkills(skillIds: List<String>) {
                    _uiState.update { it.copy(temporaryActiveSkillIds = skillIds) }
                }
            }
        } else null

        val lastAssistant = st.messages.lastOrNull { it.role == "assistant" }?.content.orEmpty()
        val started = RemCallCoordinator.startCallFromUi(
            context = getApplication(),
            sessionId = _activeSessionId.value,
            temporaryCallDelegate = tempDelegate,
            initialLastAssistant = lastAssistant
        )
        if (!started) {
            syncStageActive()
            resetIdleTimer()
        }
    }

    fun endCallMode() {
        RemCallCoordinator.endCall()
    }

    fun toggleCallMicMute() {
        RemCallCoordinator.toggleMicMute()
    }

    fun toggleCallSpeaker() {
        RemCallCoordinator.toggleSpeaker()
    }

    fun bargeInCall() {
        RemCallCoordinator.bargeIn()
    }

    fun sendCallMessage(spokenText: String) {
        RemCallCoordinator.sendCallMessage(spokenText)
    }

    /** Buat ulang WebView Live2D (dipakai tombol "Muat Ulang" saat model gagal tampil). */
    fun retryModel() {
        _uiState.update {
            it.copy(
                isModelReady = false,
                modelError = null,
                stageGeneration = it.stageGeneration + 1
            )
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun dismissLastErrorDetail() {
        _uiState.update { it.copy(lastErrorDetail = null) }
    }

    fun sendMessage() {
        sendMessageInternal(null)
    }

    fun addPendingImageUris(uris: List<Uri>) {
        if (uris.isEmpty() || _uiState.value.isThinking) return
        val remainingSlots = ChatAttachmentStorage.remainingImageSlots(_uiState.value.pendingAttachments)
        if (remainingSlots <= 0) {
            showBannerMessage("Maksimal ${ChatAttachmentStorage.MAX_ATTACHMENTS_PER_MESSAGE} gambar per pesan")
            return
        }
        val toProcess = uris.take(remainingSlots)
        val skipped = uris.size > remainingSlots
        viewModelScope.launch {
            val saved = toProcess.mapNotNull { uri ->
                ChatAttachmentStorage.compressAndSaveFromUri(getApplication(), uri)
            }
            if (saved.isNotEmpty()) {
                _uiState.update { state ->
                    val merged = (state.pendingAttachments + saved).distinct()
                    state.copy(pendingAttachments = merged)
                }
            } else {
                showBannerMessage("Gagal memproses gambar")
            }
            if (skipped) {
                showBannerMessage("Maksimal ${ChatAttachmentStorage.MAX_ATTACHMENTS_PER_MESSAGE} gambar per pesan")
            }
        }
    }

    fun addPendingDocumentUris(uris: List<Uri>) {
        if (uris.isEmpty() || _uiState.value.isThinking) return
        val remainingSlots = ChatAttachmentStorage.remainingDocumentSlots(_uiState.value.pendingAttachments)
        if (remainingSlots <= 0) {
            showBannerMessage("Maksimal ${ChatAttachmentStorage.MAX_DOCUMENTS_PER_MESSAGE} dokumen per pesan")
            return
        }
        val toProcess = uris.take(remainingSlots)
        val skipped = uris.size > remainingSlots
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
                _uiState.update { state ->
                    val merged = (state.pendingAttachments + saved).distinct()
                    state.copy(pendingAttachments = merged)
                }
            }
            when {
                firstError != null -> showBannerMessage(firstError!!)
                skipped -> showBannerMessage("Maksimal ${ChatAttachmentStorage.MAX_DOCUMENTS_PER_MESSAGE} dokumen per pesan")
            }
        }
    }

    fun removePendingAttachment(filename: String) {
        if (_uiState.value.isThinking) return
        _uiState.update { state ->
            state.copy(pendingAttachments = state.pendingAttachments.filterNot { it == filename })
        }
        viewModelScope.launch {
            deleteUnreferencedAttachments(listOf(filename))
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
        _uiState.update { state ->
            state.copy(
                isThinking = false,
                isLearningMemory = false
            )
        }
        if (_uiState.value.currentExpression == "puzzle") {
            applyExpression("none", autoRevert = false)
        }
    }

    fun selectMessageChoices(messageId: Long, selectedItems: List<String>) {
        val cleaned = selectedItems.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty() || _uiState.value.isThinking) return
        val target = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        val existingChoices = ChatChoicesCodec.decode(target.choicesJson) ?: return
        if (existingChoices.selected.isNotEmpty()) return
        val updatedChoices = existingChoices.copy(selected = cleaned)
        val encoded = ChatChoicesCodec.encode(updatedChoices)
        viewModelScope.launch {
            if (_uiState.value.isTemporaryChat || messageId < 0L) {
                _temporaryMessages.update { list ->
                    list.map { msg -> if (msg.id == messageId) msg.copy(choicesJson = encoded) else msg }
                }
            } else {
                chatDao.updateChoicesJson(messageId, encoded)
            }
            sendMessageInternal(cleaned.joinToString(", "))
        }
    }

    private fun sendMessageInternal(overrideText: String?, isCallMode: Boolean = false) {
        val isFromInput = overrideText == null
        val text = (overrideText ?: _inputText.value).trim()
        val attachments = if (isFromInput) _uiState.value.pendingAttachments else emptyList()
        if ((text.isEmpty() && attachments.isEmpty()) || _uiState.value.isThinking) return
        if (!ApiKeyStore.isLlmConfigured(getApplication())) {
            _uiState.update {
                it.copy(errorMessage = "LLM belum diatur. Isi Base URL, Model, & API Key di Setelan.")
            }
            return
        }

        if (isFromInput) {
            _inputText.value = ""
            if (attachments.isNotEmpty()) {
                _uiState.update { it.copy(pendingAttachments = emptyList()) }
            }
        }

        _thinkingStatus.value = "Menyusun konteks & keahlian..."
        _uiState.update { it.copy(isThinking = true, errorMessage = null, lastErrorDetail = null) }

        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            try {
                val nowTs = System.currentTimeMillis()
                if (_uiState.value.isTemporaryChat) {
                    val userMsgId = nextTempMsgId.getAndDecrement()
                    val userMsg = ChatMessageEntity(
                        id = userMsgId,
                        sessionId = 0L,
                        role = "user",
                        content = text,
                        createdAt = nowTs,
                        attachmentsJson = ChatAttachmentsCodec.encode(attachments)
                    )
                    val updatedMsgs = _temporaryMessages.value + userMsg
                    _temporaryMessages.value = updatedMsgs
                    val tempDocs = updatedMsgs.flatMap {
                        ChatAttachmentsCodec.decode(it.attachmentsJson)
                            .filter(ChatAttachmentStorage::isDocumentAttachment)
                    }
                    streamAssistantReply(
                        sessionId = 0L,
                        sourceUserMsgId = userMsgId,
                        historyOverride = chatOrchestrator.buildHistoryTurns(updatedMsgs.takeLast(10)),
                        isCallMode = isCallMode,
                        isTemporaryChat = true,
                        docFilesOverride = tempDocs
                    )
                } else {
                    var sid = _activeSessionId.value
                    if (sid <= 0L || chatDao.getSessionById(sid) == null) {
                        sid = createSessionWithGreeting()
                        lastRegularSessionId = sid
                        asistenPrefs.edit().putLong("asisten_current_session_id", sid).apply()
                        _activeSessionId.value = sid
                        _uiState.update { it.copy(currentSessionId = sid) }
                    }
                    val userMsgId = chatDao.insert(
                        ChatMessageEntity(
                            sessionId = sid,
                            role = "user",
                            content = text,
                            createdAt = nowTs,
                            attachmentsJson = ChatAttachmentsCodec.encode(attachments)
                        )
                    )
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
                    streamAssistantReply(
                        sessionId = sid,
                        sourceUserMsgId = userMsgId,
                        isCallMode = isCallMode
                    )
                }
            } finally {
                if (streamJob == coroutineContext[Job] && _uiState.value.isThinking) {
                    _thinkingStatus.value = ""
                    _uiState.update { it.copy(isThinking = false) }
                }
            }
        }
    }

    private suspend fun streamAssistantReply(
        sessionId: Long,
        sourceUserMsgId: Long,
        historyOverride: List<ChatTurnDto>? = null,
        isCallMode: Boolean = false,
        isTemporaryChat: Boolean = false,
        docFilesOverride: List<String> = emptyList()
    ) {
        chatOrchestrator.streamReply(
            sessionId = sessionId,
            sourceUserMsgId = sourceUserMsgId,
            historyOverride = historyOverride,
            isCallMode = isCallMode,
            isTemporaryChat = isTemporaryChat,
            docFilesOverride = docFilesOverride
        )
    }

    private fun applyExpression(name: String, autoRevert: Boolean) {
        exprRevertJob?.cancel()
        _uiState.update { it.copy(currentExpression = name) }
        if (!_uiState.value.isCallModeActive) {
            stageController.setExpression(name)
        }
        if (autoRevert && name != "none") {
            exprRevertJob = viewModelScope.launch {
                delay(6_000)
                if (_uiState.value.currentExpression == name) {
                    applyExpression("none", autoRevert = false)
                }
            }
        }
    }


    private fun showIdleBubble(line: BubbleLine, durationMs: Long = 3_500L) {
        if (!isForeground || !isAsistenTabActive || _uiState.value.isCallModeActive || _uiState.value.isStageHidden) return
        if (_uiState.value.isThinking || _uiState.value.isSpeaking) return
        audioManager.playBundledAssetClip(line.audio)
        idleBubbleJob?.cancel()
        _idleBubbleText.value = line.text
        idleBubbleJob = viewModelScope.launch {
            delay(durationMs)
            _idleBubbleText.value = null
        }
    }

    private fun hideIdleBubble() {
        idleBubbleJob?.cancel()
        _idleBubbleText.value = null
    }

    private fun resetIdleTimer() {
        idleTimerJob?.cancel()
        idleTimerJob = null
        if (!isForeground || !isAsistenTabActive || _uiState.value.isCallModeActive || _uiState.value.isStageHidden) return
        idleTimerJob = viewModelScope.launch {
            delay(30_000)
            if (!isForeground || !isAsistenTabActive || _uiState.value.isCallModeActive || _uiState.value.isStageHidden) return@launch
            showIdleBubble(idleLines.random(), 5_000L)
            val startHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            if (startHour >= 22 || startHour < 5) {
                applyExpression("sleepy", autoRevert = true)
            } else {
                stageController.playMotion("idle")
            }
            while (isForeground && isAsistenTabActive && !_uiState.value.isCallModeActive && !_uiState.value.isStageHidden) {
                delay((25_000L..40_000L).random())
                if (!isForeground || !isAsistenTabActive || _uiState.value.isCallModeActive || _uiState.value.isStageHidden) break
                showIdleBubble(idleLines.random(), 5_000L)
                val loopHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                if ((loopHour >= 22 || loopHour < 5) && (0..1).random() == 0) {
                    applyExpression("sleepy", autoRevert = true)
                } else {
                    stageController.playMotion("idle")
                }
            }
        }
    }

    // ── Live2DStageCallbacks ──────────────────────────────────────────────
    override fun onModelReady() {
        _uiState.update { it.copy(isModelReady = true, modelError = null) }
        viewModelScope.launch {
            delay(450)
            val greetMotion = if ((0..1).random() == 0) "wave" else "bow"
            stageController.playMotion(greetMotion)
            delay(4_900)
            if (_uiState.value.currentExpression == "none") {
                stageController.playMotion("idle")
            }
        }
    }

    override fun onZoneTapped(zone: String) {
        val now = System.currentTimeMillis()
        if (now - lastBubbleAt < 1_800L) return
        lastBubbleAt = now
        resetIdleTimer()

        when (zone) {
            "head" -> {
                showIdleBubble(headLines.random(), 3_500L)
                val expr = if ((0..1).random() == 0) "shame" else "nervous"
                applyExpression(expr, autoRevert = true)
            }
            "body" -> {
                showIdleBubble(bodyLines.random(), 3_000L)
                stageController.triggerNudge()
                applyExpression("surprise", autoRevert = true)
            }
            "leg" -> {
                showIdleBubble(legLines.random(), 3_000L)
                applyExpression("appeal", autoRevert = true)
            }
        }
    }

    override fun onPetTriggered() {
        resetIdleTimer()
        showIdleBubble(petLines.random(), 3_000L)
        applyExpression("happy", autoRevert = true)
    }

    override fun onModelError(message: String) {
        _uiState.update { it.copy(isModelReady = false, modelError = message) }
    }

    override fun onCleared() {
        super.onCleared()
        RemCallCoordinator.setChatTtsErrorListener(null)
        RemCallCoordinator.attachUiSnapshotProvider(null)
        if (!RemCallCoordinator.isCallActive()) {
            audioManager.stop()
        }
    }
}
