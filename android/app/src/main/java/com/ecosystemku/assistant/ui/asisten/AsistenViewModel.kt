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
import com.ecosystemku.assistant.assist.AssistCallLaunchPolicy
import com.ecosystemku.assistant.data.audio.AmbientMixPreset
import com.ecosystemku.assistant.data.audio.AmbientPlaybackController
import com.ecosystemku.assistant.data.audio.AmbientUiState
import com.ecosystemku.assistant.data.audio.BookBookmarkStore
import com.ecosystemku.assistant.data.audio.BookPlayResolution
import com.ecosystemku.assistant.data.audio.CallAudioRoute
import com.ecosystemku.assistant.data.audio.CallBargeInVadHelpers
import com.ecosystemku.assistant.data.audio.CallListeningSnapshot
import com.ecosystemku.assistant.data.audio.CallLoopInputState
import com.ecosystemku.assistant.data.audio.CallSttMode
import com.ecosystemku.assistant.data.audio.DocumentBookPlayerHelpers
import com.ecosystemku.assistant.data.audio.ListeningPlaybackActions
import com.ecosystemku.assistant.data.audio.ListeningPlayerState
import com.ecosystemku.assistant.data.audio.LocalMusicRepository
import com.ecosystemku.assistant.data.audio.LocalMusicTrack
import com.ecosystemku.assistant.data.audio.LocalPiperModelStatus
import com.ecosystemku.assistant.data.audio.MusicQueryResolution
import com.ecosystemku.assistant.data.audio.PlaybackSource
import com.ecosystemku.assistant.data.audio.RemCallAudioLoopController
import com.ecosystemku.assistant.data.audio.RemCallServiceHost
import com.ecosystemku.assistant.data.audio.RemMediaControllerHost
import com.ecosystemku.assistant.data.audio.SleepTimerPreset
import com.ecosystemku.assistant.data.audio.TtsAudioManager
import com.ecosystemku.assistant.data.audio.TtsEngineMode
import com.ecosystemku.assistant.data.audio.TtsLanguagePreset
import com.ecosystemku.assistant.data.audio.TtsProviderId
import com.ecosystemku.assistant.data.audio.TwsMicMode
import com.ecosystemku.assistant.data.local.TtsFieldKind
import com.ecosystemku.assistant.data.backup.EcosystemBackupRepository
import com.ecosystemku.assistant.data.backup.EcosystemZipImportResult
import com.ecosystemku.assistant.data.cloud.CloudAuthResult
import com.ecosystemku.assistant.data.cloud.CloudBackupPrefsKeys
import com.ecosystemku.assistant.data.cloud.CloudBackupScheduler
import com.ecosystemku.assistant.data.cloud.CloudBackupUiState
import com.ecosystemku.assistant.data.cloud.CloudRestoreFetchResult
import com.ecosystemku.assistant.data.cloud.GoogleDriveBackupClient
import com.ecosystemku.assistant.data.kg.SimilarityBenchmark
import com.ecosystemku.assistant.data.kg.SimilarityRunReport
import com.ecosystemku.assistant.data.skills.ExternalSkillSyncManager
import com.ecosystemku.assistant.data.skills.MarkdownImportCandidate
import com.ecosystemku.assistant.data.skills.RemSkillSelector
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
import com.ecosystemku.assistant.data.local.ChatActionReceiptItem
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
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import com.ecosystemku.assistant.data.local.CuciWishlistEntity
import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import com.ecosystemku.assistant.data.local.IdekuIdeaEntity
import com.ecosystemku.assistant.data.local.KgEdgeEntity
import com.ecosystemku.assistant.data.local.KgNodeEntity
import com.ecosystemku.assistant.data.local.KronikEntryEntity
import com.ecosystemku.assistant.data.local.LinkkuLinkEntity
import com.ecosystemku.assistant.data.local.UserMemoryEntity
import com.ecosystemku.assistant.data.network.ChatSseClient
import com.ecosystemku.assistant.data.network.ChatTurnDto
import com.ecosystemku.assistant.data.network.DailyOsAiClient
import com.ecosystemku.assistant.data.network.DailyOsAiResult
import com.ecosystemku.assistant.data.network.DailyOsCoachMemoryDto
import com.ecosystemku.assistant.data.network.DirectLlmClient
import com.ecosystemku.assistant.data.network.HookVariationOption
import com.ecosystemku.assistant.data.network.IdekuAiClient
import com.ecosystemku.assistant.data.network.KontenKuAiClient
import com.ecosystemku.assistant.data.network.KronikMoodClient
import com.ecosystemku.assistant.data.network.MemoryClient
import com.ecosystemku.assistant.data.network.MemoryNoiseFilter
import com.ecosystemku.assistant.data.network.MemoryProfileData
import com.ecosystemku.assistant.data.network.MemoryProfileSectionDto
import com.ecosystemku.assistant.data.network.MaxTokensPreset
import com.ecosystemku.assistant.data.network.PlannedScheduleSuggestion
import com.ecosystemku.assistant.data.network.ReasoningEffortPreset
import com.ecosystemku.assistant.data.network.RepurposeDraftResult
import com.ecosystemku.assistant.data.network.ToolCallMode
import com.ecosystemku.assistant.device.DeviceActionEvent
import com.ecosystemku.assistant.domain.asisten.AmbientMood
import com.ecosystemku.assistant.domain.asisten.AsistenPipelineFactory
import com.ecosystemku.assistant.domain.asisten.ListeningCommandHelper
import com.ecosystemku.assistant.domain.asisten.QuickMentionCommandExecutor
import com.ecosystemku.assistant.domain.asisten.OrchestratorSnapshot
import com.ecosystemku.assistant.domain.asisten.OrchestratorUiCallbacks
import com.ecosystemku.assistant.domain.asisten.RemEmotionalState
import com.ecosystemku.assistant.domain.asisten.RemSessionStore
import com.ecosystemku.assistant.domain.asisten.RemVoiceClipSelector
import com.ecosystemku.assistant.domain.asisten.SubAppSnapshotLoader
import com.ecosystemku.assistant.domain.asisten.TargetResolution
import com.ecosystemku.assistant.live2d.AndroidCostumeBaseAssetsProvider
import com.ecosystemku.assistant.live2d.CostumeOption
import com.ecosystemku.assistant.live2d.CostumePrefsKeys
import com.ecosystemku.assistant.live2d.CostumeStore
import com.ecosystemku.assistant.live2d.CostumeVisionDescriber
import com.ecosystemku.assistant.live2d.Live2DStageCallbacks
import com.ecosystemku.assistant.live2d.ResolvedSlotOccurrence
import com.ecosystemku.assistant.live2d.StageCommandResolver
import com.ecosystemku.assistant.live2d.StageParticleDensity
import com.ecosystemku.assistant.live2d.StageParticleEffect
import com.ecosystemku.assistant.live2d.StageScheduleCodec
import com.ecosystemku.assistant.live2d.StageScheduleConfig
import com.ecosystemku.assistant.live2d.StageSchedulePrefsKeys
import com.ecosystemku.assistant.live2d.StageScheduleResolver
import com.ecosystemku.assistant.live2d.StageTimeSlot
import com.ecosystemku.assistant.live2d.StageWallpaperStorage
import com.ecosystemku.assistant.live2d.WebViewLive2DStageController
import com.ecosystemku.assistant.notifications.DailyOsNotificationHelper
import com.ecosystemku.assistant.notifications.ProactiveCategory
import com.ecosystemku.assistant.notifications.ProactiveCheckRunner
import com.ecosystemku.assistant.notifications.ProactiveCheckScheduler
import com.ecosystemku.assistant.notifications.ProactivePrefsKeys
import com.ecosystemku.assistant.notifications.ProactiveRunResult
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyActions
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHistoryHelpers
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsActions
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuActions
import com.ecosystemku.assistant.ui.apps.ideku.IdekuHelpers
import com.ecosystemku.assistant.ui.apps.ideku.IdekuUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuViewMode
import com.ecosystemku.assistant.ui.apps.kontenku.ContentFunnel
import com.ecosystemku.assistant.ui.apps.kontenku.ContentStage
import com.ecosystemku.assistant.ui.apps.kontenku.HookPattern
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuActions
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuUiState
import com.ecosystemku.assistant.ui.apps.kronik.KronikActions
import com.ecosystemku.assistant.ui.apps.kronik.KronikHelpers
import com.ecosystemku.assistant.ui.apps.kronik.KronikWindowUiState
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuActions
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuHelpers
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuUiState
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt
import androidx.room.InvalidationTracker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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

    fun shouldPlayStageBubbleClip(
        isAutoIdle: Boolean,
        isChatOpen: Boolean,
        hasInputText: Boolean
    ): Boolean = !isAutoIdle || (!isChatOpen && !hasInputText)
}

internal data class CuciMoneyPrimaryDbBundle(
    val books: List<CuciBookEntity>,
    val accounts: List<CuciAccountEntity>,
    val categories: List<CuciCategoryEntity>,
    val members: List<CuciMemberEntity>
)

internal data class CuciMoneySecondaryDbBundle(
    val transactions: List<CuciTransactionEntity>,
    val windowStartDate: String,
    val masterBudgets: List<CuciMasterBudgetEntity>,
    val wishlists: List<CuciWishlistEntity>,
    val mutationVersion: Long
)

internal data class CuciMoneyPrefsSnapshot(
    val currentBookId: Long = 1L,
    val visibility: Boolean = true,
    val budgetCollapsed: Boolean = false,
    val lastAccByBook: Map<Long, Long> = emptyMap(),
    val cardStyles: Map<Long, String> = emptyMap()
)

internal data class DailyOsPrefsSnapshot(
    val isDarkTheme: Boolean = false,
    val doneSectionOpen: Boolean = true,
    val notifHabitTime: String = "07:00",
    val notifTodoTime: String = "15:00",
    val memoryDate: String = "",
    val coachMemory: DailyOsCoachMemoryDto? = null
)

internal data class IdekuPrefsSnapshot(
    val categories: List<String> = IdekuHelpers.DEFAULT_CATEGORIES,
    val viewMode: IdekuViewMode = IdekuViewMode.GROUP
)

internal data class LinkkuPrefsSnapshot(
    val hasPin: Boolean = false,
    val extraTagsNormal: List<String> = emptyList(),
    val extraTagsPriv: List<String> = emptyList()
)

internal object SubAppSliceHelpers {
    fun assembleCuciMoneyState(
        primary: CuciMoneyPrimaryDbBundle,
        transactions: List<CuciTransactionEntity>,
        masterBudgets: List<CuciMasterBudgetEntity>,
        wishlists: List<CuciWishlistEntity>,
        prefs: CuciMoneyPrefsSnapshot,
        mutationVersion: Long = 0L,
        windowStartDate: String = ""
    ): CuciMoneyUiState {
        val activeBookId = SubAppSnapshotLoader.resolveActiveBookId(primary.books, prefs.currentBookId)
        return CuciMoneyUiState(
            books = primary.books,
            accounts = primary.accounts,
            categories = primary.categories,
            members = primary.members,
            transactions = transactions,
            masterBudgets = masterBudgets,
            wishlists = wishlists,
            currentBookId = activeBookId,
            visibility = prefs.visibility,
            budgetCollapsed = prefs.budgetCollapsed,
            lastAccByBook = prefs.lastAccByBook,
            cardStyles = prefs.cardStyles,
            mutationVersion = mutationVersion,
            windowStartDate = windowStartDate
        )
    }
}

internal object StagePromptContextFormatter {
    fun resolveCostumeName(costumeId: String, availableCostumes: List<CostumeOption>): String? {
        val trimmedId = costumeId.trim()
        if (trimmedId.isEmpty()) return null
        val match = availableCostumes.firstOrNull { it.id == trimmedId }
        val name = match
            ?.displayName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: trimmedId
        val desc = match
            ?.description
            ?.trim()
            ?.trimEnd('.')
            ?.takeIf { it.isNotEmpty() }
        return if (desc != null) "$name ($desc)" else name
    }

    fun resolveParticleLabel(effectId: String?, densityId: String?): String {
        val effect = StageParticleEffect.fromIdOrDefault(effectId)
        if (effect == StageParticleEffect.NONE) return effect.label
        val density = StageParticleDensity.fromIdOrDefault(densityId)
        return "${effect.label} (${density.label})"
    }

    fun resolveWallpaperLabel(wallpaperFile: String?, wallpaperDim: Float): String {
        if (wallpaperFile.isNullOrBlank()) return "bawaan"
        val pct = (wallpaperDim.coerceIn(0f, 0.8f) * 100f).roundToInt()
        return "kustom (redup $pct%)"
    }
}

data class AsistenUiState(
    val profileName: String = "Mahfud",
    val isMuted: Boolean = false,
    val isVoiceClipMuted: Boolean = false,
    val lastBackupLabel: String = "Belum pernah",
    val cloudState: CloudBackupUiState = CloudBackupUiState(),
    val themeMode: String = "dark", // "system" | "light" | "dark"
    val remCostume: String = "maid",
    val availableCostumes: List<CostumeOption> = CostumeStore.builtInOptions(),
    val isImportingCostume: Boolean = false,
    val describingCostumeId: String? = null,
    val includeCostumesInManualBackup: Boolean = true,
    val includeCostumesInCloudBackup: Boolean = false,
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
    val stageSchedule: StageScheduleConfig = StageScheduleConfig(),
    val activeScheduleSlotId: String? = null,
    val stageParticleEffect: String = StageParticleEffect.NONE.id,
    val stageParticleDensity: String = StageParticleDensity.MEDIUM.id,
    val ambientState: AmbientUiState = AmbientUiState(),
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
    val kronikBannerMessage: String? = null,
    val deviceLocationOptIn: Boolean = false,
    val twsAssistDirectCallEnabled: Boolean = false,
    val toolCallMode: ToolCallMode = ToolCallMode.AUTO,
    val maxTokensPreset: MaxTokensPreset = MaxTokensPreset.NORMAL,
    val reasoningEffortPreset: ReasoningEffortPreset = ReasoningEffortPreset.AUTO,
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
    val isCallAudioBusy: Boolean = false,
    val callEngineLabel: String = "Klip Bawaan",
    val callBackgroundEnabled: Boolean = false,
    val callTwsMicMode: TwsMicMode = TwsMicMode.PHONE_MIC,
    val callSttMode: CallSttMode = CallSttMode.SYSTEM_SPEECH,
    val pendingOpenApp: String? = null,
    val showListeningPlayer: Boolean = false,
    val isListeningMiniBarHidden: Boolean = false,
    val requestDocumentPickerForListening: Boolean = false,
    val showMusicPickerSheet: Boolean = false,
    val musicLibraryTracks: List<LocalMusicTrack> = emptyList(),
    val musicLibraryFolders: List<String> = emptyList(),
    val musicPickerNeedsPermission: Boolean = false,
    val linkedMusicFolderName: String? = null,
    val isLoadingMusicLibrary: Boolean = false,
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
    private val asistenPrefs = application.getSharedPreferences("asisten_prefs", Context.MODE_PRIVATE)
    private val bookBookmarkStore = BookBookmarkStore(asistenPrefs)
    private val externalSkillSyncManager = ExternalSkillSyncManager(application, asistenPrefs, skillDao)
    private val linkkuPrefs = application.getSharedPreferences("linkku_prefs", Context.MODE_PRIVATE)
    private val cuciPrefs = application.getSharedPreferences("cucimoney_prefs", Context.MODE_PRIVATE)
    private val idekuPrefs = application.getSharedPreferences("ideku_prefs", Context.MODE_PRIVATE)
    private val dailyOsPrefs = application.getSharedPreferences("dailyos_prefs", Context.MODE_PRIVATE)
    private val sseClient = ChatSseClient()
    private val kronikMoodClient = KronikMoodClient(sseClient.httpClient)
    private val idekuAiClient = IdekuAiClient(sseClient.httpClient)
    private val dailyOsAiClient = DailyOsAiClient(sseClient.httpClient)
    private val kontenKuAiClient = KontenKuAiClient(sseClient.httpClient)
    private val audioManager = TtsAudioManager(application, sseClient.httpClient)
    private val callAudioLoopController = RemCallAudioLoopController(
        appContext = application,
        scope = viewModelScope,
        httpClient = sseClient.httpClient,
        audioManager = audioManager,
        onSendCallMessage = { text -> sendCallMessage(text) },
        onBargeIn = { bargeInCall() }
    )

    val stageController = WebViewLive2DStageController(this)

    private val _uiState = MutableStateFlow(AsistenUiState())
    val uiState: StateFlow<AsistenUiState> = _uiState.asStateFlow()

    private val cuciPrefsFlow = MutableStateFlow(readCuciPrefsSnapshot())
    private val dailyOsPrefsFlow = MutableStateFlow(readDailyOsPrefsSnapshot())
    private val idekuPrefsFlow = MutableStateFlow(readIdekuPrefsSnapshot())
    private val linkkuPrefsFlow = MutableStateFlow(readLinkkuPrefsSnapshot())

    val mouthLevel: StateFlow<Float> = audioManager.mouthLevel
    val callListeningState: StateFlow<CallListeningSnapshot> = callAudioLoopController.snapshot
    val listeningPlayerState: StateFlow<ListeningPlayerState> = RemMediaControllerHost.state
    private var pendingListeningAfterUpload: Boolean = false
    private var pendingMusicQueryAfterPermission: String? = null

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
    private var exprRevertJob: Job? = null
    private var idleBubbleJob: Job? = null
    private var idleTimerJob: Job? = null
    private var pendingEndCallJob: Job? = null
    private var activeCallAssistantMsgId: Long? = null
    private var activeCallFullReply: String = ""
    private var lastBubbleAt = 0L
    private var lastChatExpression: String? = null
    private var lastChatExpressionAtMs: Long = 0L
    private var currentAmbientMood: AmbientMood = AmbientMood.NEUTRAL
    private var isForeground = true
    private val _isForegroundFlow = MutableStateFlow(true)
    private var isAsistenTabActive = true

    private val pipeline = AsistenPipelineFactory.create(
        appContext = application,
        scope = viewModelScope,
        sseClient = sseClient,
        audioManager = audioManager,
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
            override fun onCallAssistantMessageSaved(messageId: Long, fullContent: String) {
                activeCallAssistantMsgId = messageId
                activeCallFullReply = fullContent
            }
            override fun resetIdleTimer() {
                this@AsistenViewModel.resetIdleTimer()
            }
            override fun hideIdleBubble() {
                this@AsistenViewModel.hideIdleBubble()
            }
        },
        onDeviceEvent = { event -> _deviceEvents.tryEmit(event) },
        onLastCuciAccSaved = { refreshCuciPrefsIntoState() }
    )
    private val subAppSnapshotLoader = pipeline.subAppSnapshotLoader
    private val kgRepository = pipeline.kgRepository
    private val behavioralSignalSync = pipeline.behavioralSignalSync
    private val skillFileStore = pipeline.skillFileStore
    private val skillRegistry = pipeline.skillRegistry
    private val skillReferenceRetriever = pipeline.skillReferenceRetriever
    private val memoryClient = pipeline.memoryClient
    private val linkkuMetaClient = pipeline.linkkuMetaClient
    private val actionDispatcher = pipeline.actionDispatcher
    private val chatOrchestrator = pipeline.orchestrator

    private val kronikExtraQuarters = MutableStateFlow(0)

    fun loadMoreKronikQuarters() {
        if (kronikWindowState.value.hasOlderQuarters) {
            kronikExtraQuarters.update { it + 1 }
        }
    }

    val kronikWindowState: StateFlow<KronikWindowUiState> =
        combine(
            kronikDao.observeVisibleDateMeta(),
            kronikExtraQuarters
        ) { allMeta, extraQuarters ->
            KronikHelpers.computeGlobalQuarterWindow(
                allMeta = allMeta,
                minEntries = 200,
                extraQuarters = extraQuarters
            )
        }
            .distinctUntilChanged()
            .flatMapLatest { plan ->
                when {
                    plan.totalPages == 0 -> flowOf(KronikWindowUiState())
                    // When all quarters are included, pass "" so legacy blank/non-ISO dates are also returned.
                    !plan.hasOlderQuarters -> kronikDao.observeVisibleEntriesFromDate("")
                        .map { entries ->
                            KronikWindowUiState(
                                entries = entries,
                                totalChapters = plan.totalChapters,
                                totalPages = plan.totalPages,
                                startChapterIndex = plan.startChapterIndex,
                                startPageNumber = plan.startPageNumber,
                                hasOlderQuarters = false
                            )
                        }
                    else -> kronikDao.observeVisibleEntriesFromDate(plan.cutoffDate)
                        .map { entries ->
                            KronikWindowUiState(
                                entries = entries,
                                totalChapters = plan.totalChapters,
                                totalPages = plan.totalPages,
                                startChapterIndex = plan.startChapterIndex,
                                startPageNumber = plan.startPageNumber,
                                hasOlderQuarters = true
                            )
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = KronikWindowUiState()
            )

    val linkkuState: StateFlow<LinkkuUiState> =
        combine(
            linkkuDao.observeAllLinks(),
            linkkuDao.observeCategories(),
            linkkuPrefsFlow
        ) { links, cats, prefs ->
            LinkkuUiState(
                links = links,
                categories = cats,
                extraTagsNormal = prefs.extraTagsNormal,
                extraTagsPriv = prefs.extraTagsPriv,
                hasPin = prefs.hasPin
            )
        }
            .onStart { subAppSnapshotLoader.ensureDefaultSeeded() }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = LinkkuUiState(
                    extraTagsNormal = linkkuPrefsFlow.value.extraTagsNormal,
                    extraTagsPriv = linkkuPrefsFlow.value.extraTagsPriv,
                    hasPin = linkkuPrefsFlow.value.hasPin
                )
            )

    private val cuciMutationVersion = AtomicLong(0L)

    private fun observeCuciTransactionsInvalidation(): Flow<Long> = callbackFlow {
        trySend(cuciMutationVersion.incrementAndGet())
        val observer = object : InvalidationTracker.Observer(arrayOf("cuci_transactions")) {
            override fun onInvalidated(tables: Set<String>) {
                trySend(cuciMutationVersion.incrementAndGet())
            }
        }
        db.invalidationTracker.addObserver(observer)
        awaitClose { db.invalidationTracker.removeObserver(observer) }
    }.conflate().flowOn(Dispatchers.IO)

    val cuciMoneyState: StateFlow<CuciMoneyUiState> = run {
        val booksFlow = cuciMoneyDao.observeBooks()
        val activeBookIdFlow = combine(booksFlow, cuciPrefsFlow) { books, prefs ->
            SubAppSnapshotLoader.resolveActiveBookId(books, prefs.currentBookId)
        }.distinctUntilChanged()
        val windowedTransactionsFlow = activeBookIdFlow.flatMapLatest { bookId ->
            val windowStart = CuciMoneyHistoryHelpers.computeWindowStartDate()
            cuciMoneyDao.observeTransactionsForBookSince(bookId, windowStart)
                .map { trxs -> trxs to windowStart }
        }
        combine(
            combine(
                booksFlow,
                cuciMoneyDao.observeAccounts(),
                cuciMoneyDao.observeCategories(),
                cuciMoneyDao.observeMembers()
            ) { books, accounts, categories, members ->
                CuciMoneyPrimaryDbBundle(
                    books = books,
                    accounts = accounts,
                    categories = categories,
                    members = members
                )
            },
            combine(
                windowedTransactionsFlow,
                cuciMoneyDao.observeMasterBudgets(),
                cuciMoneyDao.observeWishlists(),
                observeCuciTransactionsInvalidation()
            ) { trxsBundle, budgets, wishlists, mutationVersion ->
                CuciMoneySecondaryDbBundle(
                    transactions = trxsBundle.first,
                    windowStartDate = trxsBundle.second,
                    masterBudgets = budgets,
                    wishlists = wishlists,
                    mutationVersion = mutationVersion
                )
            },
            cuciPrefsFlow
        ) { primary, secondary, prefs ->
            SubAppSliceHelpers.assembleCuciMoneyState(
                primary = primary,
                transactions = secondary.transactions,
                masterBudgets = secondary.masterBudgets,
                wishlists = secondary.wishlists,
                prefs = prefs,
                mutationVersion = secondary.mutationVersion,
                windowStartDate = secondary.windowStartDate
            )
        }
            .onStart { subAppSnapshotLoader.ensureDefaultSeeded() }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = CuciMoneyUiState(
                    currentBookId = cuciPrefsFlow.value.currentBookId,
                    visibility = cuciPrefsFlow.value.visibility,
                    budgetCollapsed = cuciPrefsFlow.value.budgetCollapsed,
                    lastAccByBook = cuciPrefsFlow.value.lastAccByBook,
                    cardStyles = cuciPrefsFlow.value.cardStyles,
                    windowStartDate = CuciMoneyHistoryHelpers.computeWindowStartDate()
                )
            )
    }

    val idekuState: StateFlow<IdekuUiState> =
        combine(
            idekuDao.observeAll(),
            cuciMoneyDao.observeWishlists(),
            idekuPrefsFlow
        ) { items, wishlists, prefs ->
            IdekuUiState(
                ideas = items,
                categories = prefs.categories,
                wishlists = wishlists,
                viewMode = prefs.viewMode
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = IdekuUiState(
                categories = idekuPrefsFlow.value.categories,
                viewMode = idekuPrefsFlow.value.viewMode
            )
        )

    val dailyOsState: StateFlow<DailyOsUiState> =
        combine(
            dailyOsDao.observeHabits(),
            dailyOsDao.observeTodos(),
            dailyOsPrefsFlow
        ) { habits, todos, prefs ->
            DailyOsUiState(
                habits = habits,
                todos = todos,
                coachMemory = prefs.coachMemory,
                memoryDate = prefs.memoryDate,
                notifHabitTime = prefs.notifHabitTime,
                notifTodoTime = prefs.notifTodoTime,
                isDarkTheme = prefs.isDarkTheme,
                doneSectionOpen = prefs.doneSectionOpen
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DailyOsUiState(
                coachMemory = dailyOsPrefsFlow.value.coachMemory,
                memoryDate = dailyOsPrefsFlow.value.memoryDate,
                notifHabitTime = dailyOsPrefsFlow.value.notifHabitTime,
                notifTodoTime = dailyOsPrefsFlow.value.notifTodoTime,
                isDarkTheme = dailyOsPrefsFlow.value.isDarkTheme,
                doneSectionOpen = dailyOsPrefsFlow.value.doneSectionOpen
            )
        )

    val dailyOsNotifTimes: StateFlow<Pair<String, String>> =
        dailyOsPrefsFlow
            .map { it.notifHabitTime to it.notifTodoTime }
            .distinctUntilChanged()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = dailyOsPrefsFlow.value.notifHabitTime to dailyOsPrefsFlow.value.notifTodoTime
            )

    val kontenKuState: StateFlow<KontenKuUiState> =
        combine(
            kontenKuDao.observeProfile(),
            kontenKuDao.observeItems(),
            kontenKuDao.observeHooks()
        ) { profile, items, hooks ->
            KontenKuUiState(
                profile = profile ?: ContentProfileEntity(),
                items = items,
                hooks = hooks
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = KontenKuUiState()
        )

    private val subAppActions = AsistenSubAppActions(
        SubAppActionDeps(
            scope = viewModelScope,
            db = db,
            dailyOsPrefs = dailyOsPrefs,
            idekuPrefs = idekuPrefs,
            cuciPrefs = cuciPrefs,
            linkkuPrefs = linkkuPrefs,
            dailyOsAiClient = dailyOsAiClient,
            idekuAiClient = idekuAiClient,
            kronikMoodClient = kronikMoodClient,
            linkkuMetaClient = linkkuMetaClient,
            currentCuciMoneyState = {
                val cur = cuciMoneyState.value
                val prefs = cuciPrefsFlow.value
                val activeBookId = if (cur.books.isNotEmpty()) {
                    SubAppSnapshotLoader.resolveActiveBookId(cur.books, prefs.currentBookId)
                } else {
                    prefs.currentBookId
                }
                cur.copy(
                    currentBookId = activeBookId,
                    visibility = prefs.visibility,
                    budgetCollapsed = prefs.budgetCollapsed,
                    lastAccByBook = prefs.lastAccByBook,
                    cardStyles = prefs.cardStyles
                )
            },
            currentDailyOsState = {
                val prefs = dailyOsPrefsFlow.value
                dailyOsState.value.copy(
                    coachMemory = prefs.coachMemory,
                    memoryDate = prefs.memoryDate,
                    notifHabitTime = prefs.notifHabitTime,
                    notifTodoTime = prefs.notifTodoTime,
                    isDarkTheme = prefs.isDarkTheme,
                    doneSectionOpen = prefs.doneSectionOpen
                )
            },
            currentIdekuState = {
                val prefs = idekuPrefsFlow.value
                idekuState.value.copy(
                    categories = prefs.categories,
                    viewMode = prefs.viewMode
                )
            },
            currentLinkkuState = {
                val prefs = linkkuPrefsFlow.value
                linkkuState.value.copy(
                    hasPin = prefs.hasPin,
                    extraTagsNormal = prefs.extraTagsNormal,
                    extraTagsPriv = prefs.extraTagsPriv
                )
            },
            currentKontenKuState = { kontenKuState.value },
            onRefreshDailyOsPrefs = ::refreshDailyOsPrefsIntoState,
            onRefreshIdekuPrefs = ::refreshIdekuPrefsIntoState,
            onRefreshCuciPrefs = ::refreshCuciPrefsIntoState,
            onRefreshLinkkuPrefs = ::refreshLinkkuPrefsIntoState,
            onRefreshCoachMemory = ::checkAndRefreshCoachMemoryInBackground,
            onSyncKontenToDailyOs = ::syncKontenScheduleToDailyOs,
            onStartKontenHandoff = { item, evaluateMode -> startKontenHandoffSession(item, evaluateMode) },
            onResetCuciMoney = ::resetCuciMoneyData,
            onResetLinkku = ::resetLinkkuData,
            onResetKronik = ::resetKronikData
        )
    )
    private val costumeStore = CostumeStore(
        rootDir = File(application.filesDir, "costumes"),
        baseAssets = AndroidCostumeBaseAssetsProvider(application)
    )
    private var stageScheduleTickerJob: Job? = null
    private var pendingScheduledCostumeSlotKey: String? = null
    @Volatile
    private var pendingChatCostumeId: String? = null
    @Volatile
    private var pendingDescribeCostumeId: String? = null
    @Volatile
    private var pendingDescribeIsAuto: Boolean = false
    private val costumeSnapshotWaiters = ConcurrentHashMap<String, CompletableDeferred<Pair<String, String>>>()
    private var describeCostumeJob: Job? = null
    @Volatile
    private var displayedStageWallpaperFile: String? = null
    @Volatile
    private var displayedStageParticleEffect: String = StageParticleEffect.NONE.id
    @Volatile
    private var displayedStageParticleDensity: String = StageParticleDensity.MEDIUM.id
    private val wallpaperStorageMutex = Mutex()
    private val ambientController = AmbientPlaybackController.getInstance(application)
    private val cloudBackupDelegate = AsistenCloudBackupDelegate(
        appContext = application,
        asistenPrefs = asistenPrefs,
        backupRepository = EcosystemBackupRepository(application),
        googleDriveClient = GoogleDriveBackupClient(
            application,
            sseClient.httpClient.newBuilder()
                .connectTimeout(GoogleDriveBackupClient.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(GoogleDriveBackupClient.TRANSFER_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(GoogleDriveBackupClient.TRANSFER_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()
        ),
        onSyncSkillsAfterImport = {
            withContext(Dispatchers.IO) {
                skillRegistry.syncInternalFilesToDb()
            }
        },
        onRefreshAfterZipImport = { latestSessionId ->
            refreshAsistenPrefsIntoState()
            refreshDailyOsPrefsIntoState()
            refreshCuciPrefsIntoState()
            refreshLinkkuPrefsIntoState()
            _activeSessionId.value = latestSessionId ?: createSessionWithGreeting()
        },
        onRefreshAsistenPrefs = ::refreshAsistenPrefsIntoState,
        updateCloudState = { transform ->
            _uiState.update { it.copy(cloudState = transform(it.cloudState)) }
        },
        onSyncCostumesAfterImport = {
            refreshCostumes(reloadStageIfChanged = true)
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
        BubbleLine("💙 Eh… Tuan, ada apa tiba-tiba?", "body_5.mp3"),
    )

    private val legLines = listOf(
        BubbleLine("💙 T-Tuan… ke mana Tuan melihat?", "leg_1.mp3"),
        BubbleLine("💙 Rem harap Tuan menjaga pandangan.", "leg_2.mp3"),
        BubbleLine("💙 Rem… jadi malu.", "leg_3.mp3"),
        BubbleLine("💙 I-ih… Tuan ini jahil sekali ya.", "leg_4.mp3"),
        BubbleLine("💙 Di-di situ geli, Tuan…", "leg_5.mp3"),
    )

    private val recentStageClipsLock = Any()
    private val recentStageClips = ArrayDeque<String>()

    private fun pickStageBubbleLine(lines: List<BubbleLine>): BubbleLine =
        synchronized(recentStageClipsLock) {
            RemVoiceClipSelector.pickWithoutRecentRepeat(
                pool = lines,
                recentKeys = recentStageClips,
                maxHistory = RemVoiceClipSelector.STAGE_HISTORY_LIMIT
            ) { it.audio }
        }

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
            deviceLocationOptIn = st.deviceLocationOptIn,
            toolCallMode = st.toolCallMode,
            maxTokens = st.maxTokensPreset.tokens,
            reasoningEffort = st.reasoningEffortPreset,
            ttsEngineMode = st.ttsEngineMode,
            isStageHidden = st.isStageHidden,
            suppressChatAudio = false,
            isTemporaryChat = st.isTemporaryChat,
            temporaryActiveSkillIds = st.temporaryActiveSkillIds,
            pinnedSkillIds = if (st.isTemporaryChat) st.temporaryPinnedSkillIds else st.pinnedSkillIds,
            activeCostumeName = StagePromptContextFormatter.resolveCostumeName(st.remCostume, st.availableCostumes),
            activeParticleLabel = StagePromptContextFormatter.resolveParticleLabel(
                displayedStageParticleEffect,
                displayedStageParticleDensity
            ),
            stageWallpaperLabel = StagePromptContextFormatter.resolveWallpaperLabel(
                displayedStageWallpaperFile,
                st.stageWallpaperDim
            ),
            availableCostumeNames = st.availableCostumes.map { it.displayName }
        )
    }

    init {
        com.ecosystemku.assistant.data.local.ApiKeyStore.init(application)
        viewModelScope.launch(Dispatchers.IO) {
            costumeStore.cleanupOrphanTempDirs()
        }
        audioManager.onTtsError = { msg -> showBannerMessage(TtsAudioManager.formatErrorBanner(msg)) }
        RemCallServiceHost.onEndCallRequested = {
            viewModelScope.launch { endCallMode() }
        }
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
        val availableCostumes = costumeStore.listCostumeOptions()
        val rawCostume = asistenPrefs.getString(
            CostumePrefsKeys.PREF_ACTIVE_COSTUME,
            CostumePrefsKeys.COSTUME_MAID_ID
        ) ?: CostumePrefsKeys.COSTUME_MAID_ID
        val selectedCostume = availableCostumes.firstOrNull { it.id == rawCostume }
            ?: availableCostumes.first()
        val remCostume = selectedCostume.id
        if (remCostume != rawCostume) {
            asistenPrefs.edit().putString(CostumePrefsKeys.PREF_ACTIVE_COSTUME, remCostume).apply()
        }
        val includeCostumesManual = asistenPrefs.getBoolean(
            CostumePrefsKeys.PREF_INCLUDE_COSTUMES_MANUAL,
            true
        )
        val includeCostumesCloud = asistenPrefs.getBoolean(
            CostumePrefsKeys.PREF_INCLUDE_COSTUMES_CLOUD,
            false
        )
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
        val twsAssistDirectCall = asistenPrefs.getBoolean(
            AssistCallLaunchPolicy.PREF_TWS_ASSIST_DIRECT_CALL,
            false
        )
        val callBackground = asistenPrefs.getBoolean("asisten_call_background_enabled", false)
        val callTwsMic = TwsMicMode.fromKey(
            asistenPrefs.getString("asisten_call_tws_mic_mode", TwsMicMode.PHONE_MIC.key)
        )
        val callStt = CallSttMode.fromKey(
            asistenPrefs.getString("asisten_call_stt_mode", CallSttMode.SYSTEM_SPEECH.key)
        )
        val toolMode = ToolCallMode.fromKey(asistenPrefs.getString("asisten_tool_call_mode", ToolCallMode.AUTO.key))
        val maxTok = MaxTokensPreset.fromTokens(asistenPrefs.getInt("asisten_max_tokens_preset", MaxTokensPreset.NORMAL.tokens))
        val reasoningEffort = ReasoningEffortPreset.fromKey(
            asistenPrefs.getString("asisten_reasoning_effort_preset", ReasoningEffortPreset.AUTO.key)
        )
        val ttsMode = TtsEngineMode.fromKey(asistenPrefs.getString("asisten_tts_engine_mode", TtsEngineMode.AUTO.key))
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
        audioManager.setCallTwsMicMode(callTwsMic)
        audioManager.prewarmLocalPiperIfReady()
        audioManager.setChatAudioSuppressed(false)
        val localPiperSnap = audioManager.getLocalPiperStatus()
        val callLabel = audioManager.getCallEngineLabel()
        val stageSchedule = loadStageSchedule()
        val scheduleOccurrence = currentCycleOccurrence(stageSchedule)
        val wallpaperDir = File(app.filesDir, "stage_wallpaper")
        val existingWallpapers = StageWallpaperStorage.listExistingFileNames(wallpaperDir)
        val wpOverrideKey = asistenPrefs.getString(StageSchedulePrefsKeys.PREF_WP_LAST_KEY, null)
        val effectiveWallpaper = if (
            StageScheduleResolver.shouldApplyScheduledChange(
                enabled = stageSchedule.wallpaperScheduleEnabled,
                cycleKey = scheduleOccurrence.cycleKey,
                lastAppliedKey = wpOverrideKey
            )
        ) {
            StageScheduleResolver.resolveEffectiveWallpaperFile(
                slotWallpaper = scheduleOccurrence.slot.wallpaperFile,
                manualWallpaper = validWallpaper,
                existingFiles = existingWallpapers
            )
        } else {
            validWallpaper
        }
        val costumeOverrideKey = asistenPrefs.getString(StageSchedulePrefsKeys.PREF_COSTUME_LAST_KEY, null)
        val availableCostumeIds = availableCostumes.mapTo(mutableSetOf()) { it.id }
        val effectiveCostumeId = if (
            StageScheduleResolver.shouldApplyScheduledChange(
                enabled = stageSchedule.costumeScheduleEnabled,
                cycleKey = scheduleOccurrence.cycleKey,
                lastAppliedKey = costumeOverrideKey
            )
        ) {
            StageScheduleResolver.resolveEffectiveCostumeId(
                slotCostumeId = scheduleOccurrence.slot.costumeId,
                manualCostumeId = remCostume,
                availableIds = availableCostumeIds
            )
        } else {
            remCostume
        }
        val effectiveCostume = availableCostumes.firstOrNull { it.id == effectiveCostumeId }
            ?: selectedCostume
        val currentDisplayedCostumeId = _uiState.value.remCostume
        val appliedCostumeId = if (effectiveCostume.id != currentDisplayedCostumeId && isCostumeSwitchBlocked()) {
            pendingScheduledCostumeSlotKey = if (stageSchedule.costumeScheduleEnabled) {
                scheduleOccurrence.cycleKey
            } else {
                MANUAL_COSTUME_RESTORE_KEY
            }
            currentDisplayedCostumeId
        } else {
            pendingScheduledCostumeSlotKey = null
            stageController.setCostume(
                costume = effectiveCostume.id,
                modelUrl = if (effectiveCostume.isBuiltIn) null else effectiveCostume.versionedModelUrl()
            )
            effectiveCostume.id
        }
        displayedStageWallpaperFile = effectiveWallpaper
        applyStageWallpaperToController(effectiveWallpaper, wallpaperDim)
        val manualParticleEffect = StageParticleEffect.fromIdOrDefault(
            asistenPrefs.getString(StageSchedulePrefsKeys.PREF_PARTICLE_MANUAL, StageParticleEffect.NONE.id)
        ).id
        val particleDensity = StageParticleDensity.fromIdOrDefault(
            asistenPrefs.getString(StageSchedulePrefsKeys.PREF_PARTICLE_DENSITY, StageParticleDensity.MEDIUM.id)
        ).id
        val particleOverrideKey = asistenPrefs.getString(StageSchedulePrefsKeys.PREF_PARTICLE_LAST_KEY, null)
        val effectiveParticleEffect = if (
            StageScheduleResolver.shouldApplyScheduledChange(
                enabled = stageSchedule.particleScheduleEnabled,
                cycleKey = scheduleOccurrence.cycleKey,
                lastAppliedKey = particleOverrideKey
            )
        ) {
            StageScheduleResolver.resolveEffectiveParticleEffect(
                slotEffect = scheduleOccurrence.slot.particleEffect,
                manualEffect = manualParticleEffect
            )
        } else {
            manualParticleEffect
        }
        displayedStageParticleEffect = effectiveParticleEffect
        displayedStageParticleDensity = particleDensity
        stageController.setParticle(effectiveParticleEffect, particleDensity)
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
                remCostume = appliedCostumeId,
                availableCostumes = availableCostumes,
                includeCostumesInManualBackup = includeCostumesManual,
                includeCostumesInCloudBackup = includeCostumesCloud,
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
                twsAssistDirectCallEnabled = twsAssistDirectCall,
                callBackgroundEnabled = callBackground,
                callTwsMicMode = callTwsMic,
                callSttMode = callStt,
                toolCallMode = toolMode,
                maxTokensPreset = maxTok,
                reasoningEffortPreset = reasoningEffort,
                ttsEngineMode = ttsMode,
                inspectedTtsProvider = nextInspected,
                localPiperStatus = localPiperSnap,
                callEngineLabel = callLabel,
                voiceAutoSendEnabled = voiceAutoSend,
                memoryProfile = memProfile,
                stageFraction = frac,
                isStageHidden = stageHidden,
                stageWallpaperFile = validWallpaper,
                stageWallpaperDim = wallpaperDim,
                stageSchedule = stageSchedule,
                activeScheduleSlotId = scheduleOccurrence.slotEnum.id,
                stageParticleEffect = manualParticleEffect,
                stageParticleDensity = particleDensity,
                ambientState = ambientController.state.value
            )
        }
        syncStageActive()
        syncStageScheduleTicker()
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
                    if (sid <= 0L) flowOf(sid to emptyList())
                    else chatDao.observeRecentBySession(sid, 150).map { sid to it }
                },
                _temporaryMessages,
                _uiState.map { it.isTemporaryChat }.distinctUntilChanged()
            ) { (sid, dbMsgs), tempMsgs, isTemp ->
                Triple(isTemp, sid, if (isTemp) tempMsgs else dbMsgs)
            }.collect { (isTemp, sid, list) ->
                if (!isTemp && sid > 0L && list.isEmpty()) {
                    val seeded = RemSessionStore.ensureSessionGreetingIfEmpty(
                        chatDao = chatDao,
                        sessionId = sid,
                        profileName = _uiState.value.profileName
                    )
                    if (seeded) return@collect
                }
                _uiState.update { it.copy(messages = list) }
            }
        }

        // Pisahkan isSpeaking agar _uiState hanya update saat status bicara berubah
        viewModelScope.launch {
            audioManager.isSpeaking.collect { speaking ->
                _uiState.update { it.copy(isSpeaking = speaking) }
                if (!speaking) {
                    flushPendingCostumeSwitch()
                }
                ambientController.setSpeaking(speaking)
            }
        }

        viewModelScope.launch {
            ambientController.state.collect { ambient ->
                _uiState.update { it.copy(ambientState = ambient) }
            }
        }

        viewModelScope.launch {
            ambientController.bannerEvents.collect { msg ->
                showBannerMessage(msg)
            }
        }

        viewModelScope.launch {
            _uiState.map { it.isThinking }.distinctUntilChanged().collect { thinking ->
                if (!thinking) {
                    flushPendingCostumeSwitch()
                }
            }
        }

        viewModelScope.launch {
            audioManager.isCallAudioBusy.collect { busy ->
                _uiState.update { it.copy(isCallAudioBusy = busy) }
            }
        }

        viewModelScope.launch {
            audioManager.callAudioRoute.collect { route ->
                _uiState.update {
                    it.copy(
                        callAudioRoute = route,
                        isCallSpeakerOn = route == CallAudioRoute.SPEAKER
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                _uiState.map { st ->
                    CallLoopInputState(
                        isCallActive = st.isCallModeActive,
                        isForegroundActive = true,
                        backgroundEnabled = st.callBackgroundEnabled,
                        sttMode = st.callSttMode,
                        twsMicMode = st.callTwsMicMode,
                        isMicMuted = st.isCallMicMuted,
                        isThinking = st.isThinking,
                        isSpeakingOrBusy = st.isSpeaking || st.isCallAudioBusy,
                        callAudioRoute = st.callAudioRoute,
                        mouthLevel = 0f
                    )
                }.distinctUntilChanged(),
                _isForegroundFlow
            ) { base, fg ->
                base.copy(
                    isForegroundActive = fg,
                    mouthLevel = audioManager.mouthLevel.value
                )
            }.collect { input ->
                callAudioLoopController.syncState(input)
            }
        }

        viewModelScope.launch {
            audioManager.mouthLevel.collect { level ->
                if (_uiState.value.isCallModeActive) {
                    callAudioLoopController.updateMouthLevel(level)
                }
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

        resetIdleTimer()
    }

    fun onInputChanged(value: String) {
        val changed = _inputText.value != value
        _inputText.value = value
        if (changed) {
            resetIdleTimer()
        }
    }

    fun openChatWithPrefill(prefill: String) {
        _uiState.update { it.copy(isChatOpen = true) }
        _inputText.value = prefill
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
            syncAmbientMood(resetToNeutral = true)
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
            restoreSessionAmbientMood(restoreId)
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
            if (curId > 0L && chatDao.countBySessionAndRole(curId, "user") == 0) {
                _uiState.update { it.copy(currentSessionId = curId, isTemporaryChat = false) }
                syncAmbientMood(resetToNeutral = true)
                showBannerMessage("Sesi baru sudah siap")
                return@launch
            }
            val newId = createSessionWithGreeting()
            lastRegularSessionId = newId
            asistenPrefs.edit().putLong("asisten_current_session_id", newId).apply()
            _activeSessionId.value = newId
            _uiState.update { it.copy(currentSessionId = newId, isTemporaryChat = false) }
            syncAmbientMood(resetToNeutral = true)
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
            restoreSessionAmbientMood(sessionId)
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
        val dbRefs = chatDao.getAllAttachmentsJson()
            .flatMap { ChatAttachmentsCodec.decode(it) }
        val tempRefs = _temporaryMessages.value
            .flatMap { ChatAttachmentsCodec.decode(it.attachmentsJson) }
        val remainingRefs = (dbRefs + tempRefs).toSet()
        val pendingRefs = _uiState.value.pendingAttachments.toSet()
        val toDelete = filenames.filter { it !in remainingRefs && it !in pendingRefs }
        if (toDelete.isNotEmpty()) {
            toDelete.forEach { filename ->
                RemMediaControllerHost.clearIfMatching(filename)
                bookBookmarkStore.remove(filename)
            }
            withContext(Dispatchers.IO) {
                ChatAttachmentStorage.deleteFiles(getApplication(), toDelete)
            }
        }
    }

    fun deleteChatSession(sessionId: Long) {
        if (_uiState.value.isThinking) return
        viewModelScope.launch {
            audioManager.stop()
            val sessionFiles = chatDao.getSessionAttachmentsJsonDesc(sessionId)
                .flatMap { ChatAttachmentsCodec.decode(it) }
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
                val sessionFiles = chatDao.getSessionAttachmentsJsonDesc(sid)
                    .flatMap { ChatAttachmentsCodec.decode(it) }
                chatDao.deleteBySession(sid)
                deleteUnreferencedAttachments(sessionFiles)
                chatDao.updateSession(sid, "Obrolan Baru", System.currentTimeMillis())
                chatDao.updateRollingSummary(sid, null, 0)
                chatDao.updateActiveSkills(sid, "[]")
            } else {
                chatDao.clearAll()
                chatDao.clearAllSessions()
                RemMediaControllerHost.stopAndClear()
                bookBookmarkStore.pruneMissing(emptySet())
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
        com.ecosystemku.assistant.widgets.RemWidgetUpdater.refreshAll(getApplication())
    }

    fun refreshCostumes(reloadStageIfChanged: Boolean = false) {
        viewModelScope.launch {
            val prevActive = _uiState.value.remCostume
            val options = withContext(Dispatchers.IO) { costumeStore.listCostumeOptions() }
            val prefId = asistenPrefs.getString(
                CostumePrefsKeys.PREF_ACTIVE_COSTUME,
                CostumePrefsKeys.COSTUME_MAID_ID
            ) ?: CostumePrefsKeys.COSTUME_MAID_ID
            val resolvedManual = options.firstOrNull { it.id == prefId } ?: options.first()
            if (resolvedManual.id != prefId) {
                asistenPrefs.edit().putString(CostumePrefsKeys.PREF_ACTIVE_COSTUME, resolvedManual.id).apply()
            }
            val schedule = loadStageSchedule()
            val occurrence = currentCycleOccurrence(schedule)
            val overrideKey = asistenPrefs.getString(StageSchedulePrefsKeys.PREF_COSTUME_LAST_KEY, null)
            val effectiveId = if (
                StageScheduleResolver.shouldApplyScheduledChange(
                    enabled = schedule.costumeScheduleEnabled,
                    cycleKey = occurrence.cycleKey,
                    lastAppliedKey = overrideKey
                )
            ) {
                StageScheduleResolver.resolveEffectiveCostumeId(
                    slotCostumeId = occurrence.slot.costumeId,
                    manualCostumeId = resolvedManual.id,
                    availableIds = options.mapTo(mutableSetOf()) { it.id }
                )
            } else {
                resolvedManual.id
            }
            val resolved = options.firstOrNull { it.id == effectiveId } ?: resolvedManual
            val changed = resolved.id != prevActive
            val deferSwitch = reloadStageIfChanged && changed && isCostumeSwitchBlocked()
            if (deferSwitch) {
                pendingScheduledCostumeSlotKey = if (schedule.costumeScheduleEnabled) {
                    occurrence.cycleKey
                } else {
                    MANUAL_COSTUME_RESTORE_KEY
                }
            }
            _uiState.update {
                it.copy(
                    availableCostumes = options,
                    remCostume = if (deferSwitch) prevActive else resolved.id,
                    activeScheduleSlotId = occurrence.slotEnum.id,
                    isModelReady = if (reloadStageIfChanged && changed && !deferSwitch) false else it.isModelReady,
                    modelError = if (reloadStageIfChanged && changed && !deferSwitch) null else it.modelError
                )
            }
            if (reloadStageIfChanged && changed && !deferSwitch) {
                pendingScheduledCostumeSlotKey = null
                if (pendingDescribeCostumeId != resolved.id) {
                    pendingDescribeCostumeId = null
                    pendingDescribeIsAuto = false
                }
                stageController.setCostume(
                    costume = resolved.id,
                    modelUrl = if (resolved.isBuiltIn) null else resolved.versionedModelUrl()
                )
            }
        }
    }

    fun importCostumeZip(uri: Uri) {
        if (_uiState.value.isImportingCostume) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingCostume = true) }
            try {
                val suggestedName = withContext(Dispatchers.IO) {
                    resolveDisplayNameFromUri(app, uri)
                }
                val result = withContext(Dispatchers.IO) {
                    val stream = app.contentResolver.openInputStream(uri)
                        ?: throw IllegalArgumentException("Tidak dapat membuka file ZIP terpilih.")
                    stream.use { ins ->
                        costumeStore.importCostumeZip(ins, suggestedFileName = suggestedName)
                    }
                }
                result.onSuccess { record ->
                    val options = withContext(Dispatchers.IO) { costumeStore.listCostumeOptions() }
                    val newOption = options.firstOrNull { it.id == record.id }
                    val schedule = loadStageSchedule()
                    val occurrence = currentCycleOccurrence(schedule)
                    val editor = asistenPrefs.edit().putString(CostumePrefsKeys.PREF_ACTIVE_COSTUME, record.id)
                    if (schedule.costumeScheduleEnabled) {
                        editor.putString(StageSchedulePrefsKeys.PREF_COSTUME_LAST_KEY, occurrence.cycleKey)
                    }
                    editor.apply()
                    pendingScheduledCostumeSlotKey = null
                    val willAutoDescribe = DirectLlmClient.resolveVisionConfig() != null &&
                        _uiState.value.describingCostumeId == null &&
                        !_uiState.value.isStageHidden
                    if (willAutoDescribe) {
                        pendingDescribeCostumeId = record.id
                        pendingDescribeIsAuto = true
                    } else if (pendingDescribeCostumeId != null) {
                        pendingDescribeCostumeId = null
                        pendingDescribeIsAuto = false
                    }
                    _uiState.update {
                        it.copy(
                            availableCostumes = options,
                            remCostume = record.id,
                            activeScheduleSlotId = occurrence.slotEnum.id,
                            isModelReady = false,
                            modelError = null
                        )
                    }
                    stageController.setCostume(
                        costume = record.id,
                        modelUrl = newOption?.versionedModelUrl() ?: "/costumes/${record.id}/${CostumeStore.MODEL_JSON_FILENAME}?v=${record.importedAtMs}"
                    )
                    val suffix = if (willAutoDescribe) " — menganalisis tampilan..." else ""
                    showBannerMessage("Kostum \"${record.displayName}\" berhasil diimpor$suffix")
                }.onFailure { err ->
                    showBannerMessage("Gagal impor kostum: ${err.message ?: "format ZIP tidak valid"}")
                }
            } catch (t: Throwable) {
                showBannerMessage("Gagal impor kostum: ${t.message ?: "terjadi kesalahan"}")
            } finally {
                _uiState.update { it.copy(isImportingCostume = false) }
            }
        }
    }

    fun renameCostume(id: String, newName: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { costumeStore.renameCostume(id, newName) }
            result.onSuccess { updated ->
                val options = withContext(Dispatchers.IO) { costumeStore.listCostumeOptions() }
                _uiState.update { it.copy(availableCostumes = options) }
                showBannerMessage("Nama kostum diubah ke \"${updated.displayName}\"")
            }.onFailure { err ->
                showBannerMessage(err.message ?: "Gagal mengubah nama kostum")
            }
        }
    }

    fun updateCostumeDescription(id: String, description: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { costumeStore.updateCostumeDescription(id, description) }
            result.onSuccess { updated ->
                val options = withContext(Dispatchers.IO) { costumeStore.listCostumeOptions() }
                _uiState.update { it.copy(availableCostumes = options) }
                val msg = if (updated.description.isEmpty()) {
                    "Deskripsi kostum \"${updated.displayName}\" dihapus"
                } else {
                    "Deskripsi kostum \"${updated.displayName}\" disimpan"
                }
                showBannerMessage(msg)
            }.onFailure { err ->
                showBannerMessage(err.message ?: "Gagal menyimpan deskripsi kostum")
            }
        }
    }

    fun analyzeCostumeDescription(id: String) {
        if (id in CostumePrefsKeys.RESERVED_IDS) {
            showBannerMessage("Kostum bawaan sudah memiliki deskripsi default.")
            return
        }
        if (_uiState.value.describingCostumeId != null) {
            showBannerMessage("Masih menganalisis kostum lain, tunggu sebentar.")
            return
        }
        if (DirectLlmClient.resolveVisionConfig() == null) {
            showBannerMessage(DirectLlmClient.LLM_MISSING_MESSAGE)
            return
        }
        if (_uiState.value.isStageHidden) {
            showBannerMessage("Tampilkan panggung Rem terlebih dahulu lalu coba analisis lagi.")
            return
        }
        val target = _uiState.value.availableCostumes.firstOrNull { it.id == id }
        if (target == null) {
            showBannerMessage("Kostum tidak ditemukan.")
            return
        }
        if (_uiState.value.remCostume != target.id) {
            pendingDescribeCostumeId = target.id
            pendingDescribeIsAuto = false
            setRemCostume(target.id)
            showBannerMessage("Memuat kostum \"${target.displayName}\" untuk dianalisis...")
            return
        }
        if (!_uiState.value.isModelReady) {
            pendingDescribeCostumeId = target.id
            pendingDescribeIsAuto = false
            showBannerMessage("Menunggu model kostum siap untuk dianalisis...")
            return
        }
        runCostumeVisionDescription(target.id, isAuto = false, waitRenderMs = 0L)
    }

    private fun runCostumeVisionDescription(
        costumeId: String,
        isAuto: Boolean,
        waitRenderMs: Long
    ) {
        if (costumeId in CostumePrefsKeys.RESERVED_IDS) return
        val targetOption = _uiState.value.availableCostumes.firstOrNull { it.id == costumeId } ?: return
        var claimed = false
        _uiState.update { st ->
            if (st.describingCostumeId != null) {
                st
            } else {
                claimed = true
                st.copy(describingCostumeId = costumeId)
            }
        }
        if (!claimed) return

        val expectedImportedAtMs = targetOption.importedAtMs
        describeCostumeJob = viewModelScope.launch {
            try {
                if (waitRenderMs > 0L) delay(waitRenderMs)
                if (_uiState.value.remCostume != costumeId || _uiState.value.isStageHidden) return@launch

                val requestId = UUID.randomUUID().toString()
                val deferred = CompletableDeferred<Pair<String, String>>()
                costumeSnapshotWaiters[requestId] = deferred
                val snapshot = try {
                    stageController.captureCostumeSnapshot(requestId, costumeId)
                    withTimeoutOrNull(10_000L) { deferred.await() }
                } finally {
                    costumeSnapshotWaiters.remove(requestId)
                }

                if (snapshot == null ||
                    snapshot.first != costumeId ||
                    !CostumeVisionDescriber.isValidSnapshotDataUrl(snapshot.second)
                ) {
                    if (!isAuto) {
                        showBannerMessage("Gagal mengambil gambar kostum. Pastikan panggung Rem tampil lalu coba lagi.")
                    } else {
                        showBannerMessage("Kostum diimpor, namun snapshot otomatis gagal. Analisis ulang lewat Kelola Kostum.")
                    }
                    return@launch
                }

                val visionResult = CostumeVisionDescriber.describe(sseClient.httpClient, snapshot.second)
                visionResult.onSuccess { desc ->
                    val saveResult = withContext(Dispatchers.IO) {
                        val stillSameCostume = costumeStore.listCostumeRecords().any {
                            it.id == costumeId && it.importedAtMs == expectedImportedAtMs
                        }
                        if (!stillSameCostume) {
                            return@withContext null
                        }
                        costumeStore.updateCostumeDescription(costumeId, desc)
                    } ?: return@onSuccess
                    saveResult.onSuccess { updated ->
                        val options = withContext(Dispatchers.IO) { costumeStore.listCostumeOptions() }
                        _uiState.update { it.copy(availableCostumes = options) }
                        showBannerMessage("Deskripsi kostum \"${updated.displayName}\" diperbarui AI")
                    }.onFailure { err ->
                        showBannerMessage(err.message ?: "Gagal menyimpan deskripsi kostum")
                    }
                }.onFailure { err ->
                    val detail = err.message ?: "gagal menghubungi model vision"
                    if (isAuto) {
                        showBannerMessage("Kostum diimpor, namun analisis AI otomatis dilewati: $detail")
                    } else {
                        showBannerMessage("Gagal analisis kostum: $detail")
                    }
                }
            } finally {
                _uiState.update { st ->
                    if (st.describingCostumeId == costumeId) {
                        describeCostumeJob = null
                        st.copy(describingCostumeId = null)
                    } else st
                }
            }
        }
    }

    fun deleteCostume(id: String) {
        viewModelScope.launch {
            if (pendingChatCostumeId == id) {
                pendingChatCostumeId = null
            }
            if (pendingDescribeCostumeId == id) {
                pendingDescribeCostumeId = null
                pendingDescribeIsAuto = false
            }
            if (_uiState.value.describingCostumeId == id) {
                describeCostumeJob?.cancel()
                describeCostumeJob = null
            }
            val result = withContext(Dispatchers.IO) { costumeStore.deleteCostume(id) }
            result.onSuccess {
                val options = withContext(Dispatchers.IO) { costumeStore.listCostumeOptions() }
                val currentSchedule = loadStageSchedule()
                val sanitizedSchedule = StageScheduleResolver.sanitizeDeletedCostume(currentSchedule, id)
                if (sanitizedSchedule != currentSchedule) {
                    saveStageSchedule(sanitizedSchedule)
                }
                val manualPref = asistenPrefs.getString(
                    CostumePrefsKeys.PREF_ACTIVE_COSTUME,
                    CostumePrefsKeys.COSTUME_MAID_ID
                ) ?: CostumePrefsKeys.COSTUME_MAID_ID
                if (manualPref == id) {
                    asistenPrefs.edit()
                        .putString(CostumePrefsKeys.PREF_ACTIVE_COSTUME, CostumePrefsKeys.COSTUME_MAID_ID)
                        .remove(StageSchedulePrefsKeys.PREF_COSTUME_LAST_KEY)
                        .apply()
                    pendingScheduledCostumeSlotKey = null
                }
                val deletedActive = _uiState.value.remCostume == id
                if (deletedActive) {
                    val occurrence = currentCycleOccurrence(sanitizedSchedule)
                    val fallbackManual = asistenPrefs.getString(
                        CostumePrefsKeys.PREF_ACTIVE_COSTUME,
                        CostumePrefsKeys.COSTUME_MAID_ID
                    ) ?: CostumePrefsKeys.COSTUME_MAID_ID
                    val fallbackId = StageScheduleResolver.resolveEffectiveCostumeId(
                        slotCostumeId = if (sanitizedSchedule.costumeScheduleEnabled) occurrence.slot.costumeId else null,
                        manualCostumeId = fallbackManual,
                        availableIds = options.mapTo(mutableSetOf()) { it.id }
                    )
                    val fallbackOption = options.firstOrNull { it.id == fallbackId } ?: options.first()
                    _uiState.update {
                        it.copy(
                            availableCostumes = options,
                            remCostume = fallbackOption.id,
                            stageSchedule = sanitizedSchedule,
                            activeScheduleSlotId = occurrence.slotEnum.id,
                            isModelReady = false,
                            modelError = null
                        )
                    }
                    stageController.setCostume(
                        costume = fallbackOption.id,
                        modelUrl = if (fallbackOption.isBuiltIn) null else fallbackOption.versionedModelUrl()
                    )
                } else {
                    _uiState.update {
                        it.copy(
                            availableCostumes = options,
                            stageSchedule = sanitizedSchedule
                        )
                    }
                }
                showBannerMessage("Kostum berhasil dihapus")
            }.onFailure { err ->
                showBannerMessage(err.message ?: "Gagal menghapus kostum")
            }
        }
    }

    fun setRemCostume(costumeId: String) {
        val options = _uiState.value.availableCostumes.ifEmpty { CostumeStore.builtInOptions() }
        val target = options.firstOrNull { it.id == costumeId } ?: options.first()
        val schedule = loadStageSchedule()
        val occurrence = currentCycleOccurrence(schedule)
        val editor = asistenPrefs.edit().putString(CostumePrefsKeys.PREF_ACTIVE_COSTUME, target.id)
        if (schedule.costumeScheduleEnabled) {
            editor.putString(StageSchedulePrefsKeys.PREF_COSTUME_LAST_KEY, occurrence.cycleKey)
        }
        editor.apply()
        pendingScheduledCostumeSlotKey = null
        pendingChatCostumeId = null
        if (pendingDescribeCostumeId != target.id) {
            pendingDescribeCostumeId = null
            pendingDescribeIsAuto = false
        }
        if (_uiState.value.remCostume == target.id) {
            _uiState.update { it.copy(activeScheduleSlotId = occurrence.slotEnum.id) }
            return
        }
        _uiState.update {
            it.copy(
                remCostume = target.id,
                activeScheduleSlotId = occurrence.slotEnum.id,
                isModelReady = false,
                modelError = null
            )
        }
        stageController.setCostume(
            costume = target.id,
            modelUrl = if (target.isBuiltIn) null else target.versionedModelUrl()
        )
        showBannerMessage("Kostum · ${target.displayName}")
    }

    private fun flushPendingCostumeSwitch() {
        if (isCostumeSwitchBlocked()) return
        val pendingChatId = pendingChatCostumeId
        if (pendingChatId != null) {
            pendingChatCostumeId = null
            setRemCostume(pendingChatId)
            return
        }
        if (pendingScheduledCostumeSlotKey != null) {
            evaluateStageSchedule()
        }
    }

    fun executeStageCostumeCommand(query: String) {
        val options = _uiState.value.availableCostumes.ifEmpty { CostumeStore.builtInOptions() }
        when (val res = StageCommandResolver.resolveCostume(query, options)) {
            is TargetResolution.Found -> {
                if (isCostumeSwitchBlocked()) {
                    pendingChatCostumeId = res.item.id
                    pendingScheduledCostumeSlotKey = null
                    showBannerMessage("Kostum akan diganti ke ${res.item.displayName} setelah Rem selesai bicara.")
                } else {
                    setRemCostume(res.item.id)
                }
            }
            is TargetResolution.Ambiguous -> {
                val names = res.candidates.joinToString(", ") { it.displayName }
                showBannerMessage("Beberapa kostum cocok dengan \"$query\": $names.")
            }
            TargetResolution.NotFound -> {
                val names = options.joinToString(", ") { it.displayName }
                showBannerMessage("Kostum \"$query\" tidak ditemukan. Tersedia: $names.")
            }
        }
    }

    fun executeStageParticleCommand(effectQuery: String, densityQuery: String?) {
        val cmd = StageCommandResolver.resolveParticle(effectQuery, densityQuery)
        if (cmd.effect == null && cmd.density == null) {
            val allLabels = StageParticleEffect.entries.joinToString(", ") { it.label }
            showBannerMessage("Efek partikel \"$effectQuery\" tidak dikenal. Tersedia: $allLabels.")
            return
        }
        val effectiveDensity = if (cmd.effect == StageParticleEffect.NONE) null else cmd.density
        val nextDensity = effectiveDensity?.id ?: displayedStageParticleDensity
        val nextEffect = cmd.effect?.id ?: displayedStageParticleEffect
        val editor = asistenPrefs.edit()
        if (effectiveDensity != null) {
            editor.putString(StageSchedulePrefsKeys.PREF_PARTICLE_DENSITY, nextDensity)
            displayedStageParticleDensity = nextDensity
        }
        var nextSlotId = _uiState.value.activeScheduleSlotId
        if (cmd.effect != null) {
            val schedule = loadStageSchedule()
            val occurrence = currentCycleOccurrence(schedule)
            nextSlotId = occurrence.slotEnum.id
            editor.putString(StageSchedulePrefsKeys.PREF_PARTICLE_MANUAL, nextEffect)
            if (schedule.particleScheduleEnabled) {
                editor.putString(StageSchedulePrefsKeys.PREF_PARTICLE_LAST_KEY, occurrence.cycleKey)
            }
            displayedStageParticleEffect = nextEffect
        }
        editor.apply()
        _uiState.update {
            it.copy(
                stageParticleEffect = if (cmd.effect != null) nextEffect else it.stageParticleEffect,
                stageParticleDensity = if (effectiveDensity != null) nextDensity else it.stageParticleDensity,
                activeScheduleSlotId = nextSlotId
            )
        }
        stageController.setParticle(nextEffect, nextDensity)
        val effObj = StageParticleEffect.fromIdOrDefault(nextEffect)
        val denObj = StageParticleDensity.fromIdOrDefault(nextDensity)
        val label = if (effObj == StageParticleEffect.NONE) {
            if (cmd.effect == null && cmd.density != null) {
                "Kepadatan partikel disetel ke ${denObj.label} (partikel saat ini masih mati)"
            } else {
                "Partikel panggung dimatikan"
            }
        } else {
            "Partikel panggung: ${effObj.label} (${denObj.label})"
        }
        showBannerMessage(label)
    }

    fun setIncludeCostumesInManualBackup(enabled: Boolean) {
        asistenPrefs.edit().putBoolean(CostumePrefsKeys.PREF_INCLUDE_COSTUMES_MANUAL, enabled).apply()
        _uiState.update { it.copy(includeCostumesInManualBackup = enabled) }
    }

    fun setIncludeCostumesInCloudBackup(enabled: Boolean) {
        asistenPrefs.edit().putBoolean(CostumePrefsKeys.PREF_INCLUDE_COSTUMES_CLOUD, enabled).apply()
        _uiState.update { it.copy(includeCostumesInCloudBackup = enabled) }
    }

    private fun resolveDisplayNameFromUri(app: Application, uri: Uri): String? = runCatching {
        app.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        } ?: uri.lastPathSegment
    }.getOrNull()

    private fun applyStageWallpaperToController(fileName: String?, dimAlpha: Float) {
        val url = fileName
            ?.takeIf { it.isNotBlank() }
            ?.let { "https://appassets.androidplatform.net/wallpaper/$it" }
        stageController.setBackground(url, dimAlpha)
    }

    fun setStageWallpaper(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            var savedName: String? = null
            var occurrence: ResolvedSlotOccurrence? = null
            wallpaperStorageMutex.withLock {
                savedName = withContext(Dispatchers.IO) {
                    decodeAndSaveWallpaperFile(app, uri, filePrefix = "manual")
                }
                val fileName = savedName ?: return@withLock
                val schedule = loadStageSchedule()
                val currentOcc = currentCycleOccurrence(schedule)
                occurrence = currentOcc
                val editor = asistenPrefs.edit().putString("asisten_wallpaper_file", fileName)
                if (schedule.wallpaperScheduleEnabled) {
                    editor.putString(StageSchedulePrefsKeys.PREF_WP_LAST_KEY, currentOcc.cycleKey)
                }
                editor.apply()
                withContext(Dispatchers.IO) {
                    val keepFiles = StageScheduleResolver.referencedWallpaperFiles(schedule, fileName)
                    StageWallpaperStorage.cleanupUnusedFiles(File(app.filesDir, "stage_wallpaper"), keepFiles)
                }
            }
            val finalName = savedName
            if (finalName == null) {
                showBannerMessage("Gagal memuat gambar wallpaper")
                return@launch
            }
            displayedStageWallpaperFile = finalName
            _uiState.update {
                it.copy(
                    stageWallpaperFile = finalName,
                    activeScheduleSlotId = occurrence?.slotEnum?.id ?: it.activeScheduleSlotId
                )
            }
            applyStageWallpaperToController(finalName, _uiState.value.stageWallpaperDim)
            showBannerMessage("Wallpaper Rem diperbarui")
        }
    }

    fun setStageWallpaperDim(dim: Float) {
        val clamped = dim.coerceIn(0f, 0.8f)
        asistenPrefs.edit().putFloat("asisten_wallpaper_dim", clamped).apply()
        val activeFile = displayedStageWallpaperFile ?: _uiState.value.stageWallpaperFile
        _uiState.update { it.copy(stageWallpaperDim = clamped) }
        applyStageWallpaperToController(activeFile, clamped)
    }

    fun clearStageWallpaper() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            var occurrence: ResolvedSlotOccurrence? = null
            wallpaperStorageMutex.withLock {
                val schedule = loadStageSchedule()
                val currentOcc = currentCycleOccurrence(schedule)
                occurrence = currentOcc
                val editor = asistenPrefs.edit().remove("asisten_wallpaper_file")
                if (schedule.wallpaperScheduleEnabled) {
                    editor.putString(StageSchedulePrefsKeys.PREF_WP_LAST_KEY, currentOcc.cycleKey)
                }
                editor.apply()
                withContext(Dispatchers.IO) {
                    val keepFiles = StageScheduleResolver.referencedWallpaperFiles(schedule, null)
                    StageWallpaperStorage.cleanupUnusedFiles(File(app.filesDir, "stage_wallpaper"), keepFiles)
                }
            }
            displayedStageWallpaperFile = null
            _uiState.update {
                it.copy(
                    stageWallpaperFile = null,
                    activeScheduleSlotId = occurrence?.slotEnum?.id ?: it.activeScheduleSlotId
                )
            }
            applyStageWallpaperToController(null, _uiState.value.stageWallpaperDim)
            showBannerMessage("Wallpaper Rem dikembalikan ke default")
        }
    }

    fun setWallpaperScheduleEnabled(enabled: Boolean) {
        val updated = loadStageSchedule().copy(wallpaperScheduleEnabled = enabled)
        saveStageSchedule(updated)
        if (enabled) {
            asistenPrefs.edit().remove(StageSchedulePrefsKeys.PREF_WP_LAST_KEY).apply()
            evaluateStageSchedule(forceWallpaper = true)
        } else {
            val app = getApplication<Application>()
            val rawManual = asistenPrefs.getString("asisten_wallpaper_file", null)?.trim()?.takeIf { it.isNotEmpty() }
            val validManual = rawManual?.takeIf { File(File(app.filesDir, "stage_wallpaper"), it).exists() }
            displayedStageWallpaperFile = validManual
            applyStageWallpaperToController(validManual, _uiState.value.stageWallpaperDim)
        }
    }

    fun setCostumeScheduleEnabled(enabled: Boolean) {
        val updated = loadStageSchedule().copy(costumeScheduleEnabled = enabled)
        saveStageSchedule(updated)
        pendingScheduledCostumeSlotKey = null
        if (enabled) {
            asistenPrefs.edit().remove(StageSchedulePrefsKeys.PREF_COSTUME_LAST_KEY).apply()
            evaluateStageSchedule(forceCostume = true)
        } else {
            val options = _uiState.value.availableCostumes.ifEmpty { costumeStore.listCostumeOptions() }
            val manualPref = asistenPrefs.getString(
                CostumePrefsKeys.PREF_ACTIVE_COSTUME,
                CostumePrefsKeys.COSTUME_MAID_ID
            ) ?: CostumePrefsKeys.COSTUME_MAID_ID
            val target = options.firstOrNull { it.id == manualPref } ?: options.first()
            if (target.id != _uiState.value.remCostume && isCostumeSwitchBlocked()) {
                pendingScheduledCostumeSlotKey = MANUAL_COSTUME_RESTORE_KEY
            } else {
                applyScheduledCostume(target.id, options)
            }
        }
    }

    fun setStageScheduleSlotTime(slotId: String, hour: Int, minute: Int) {
        val targetSlot = StageTimeSlot.fromId(slotId) ?: return
        val minuteOfDay = (hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59)).coerceIn(0, 1439)
        val current = loadStageSchedule()
        val prevOccurrence = currentCycleOccurrence(current)
        val updated = current.copy(
            slots = current.slots.map { slot ->
                if (slot.slotId == targetSlot.id) slot.copy(startMinuteOfDay = minuteOfDay) else slot
            }
        )
        val nextOccurrence = currentCycleOccurrence(updated)
        val activeSlotChanged = nextOccurrence.cycleKey != prevOccurrence.cycleKey
        if (activeSlotChanged) {
            asistenPrefs.edit()
                .remove(StageSchedulePrefsKeys.PREF_WP_LAST_KEY)
                .remove(StageSchedulePrefsKeys.PREF_COSTUME_LAST_KEY)
                .remove(StageSchedulePrefsKeys.PREF_PARTICLE_LAST_KEY)
                .apply()
        }
        saveStageSchedule(updated)
        evaluateStageSchedule(
            forceWallpaper = activeSlotChanged && updated.wallpaperScheduleEnabled,
            forceCostume = activeSlotChanged && updated.costumeScheduleEnabled,
            forceParticle = activeSlotChanged && updated.particleScheduleEnabled
        )
    }

    fun setStageScheduleSlotWallpaper(slotId: String, uri: Uri) {
        val targetSlot = StageTimeSlot.fromId(slotId) ?: return
        viewModelScope.launch {
            val app = getApplication<Application>()
            var savedName: String? = null
            var isTargetActive = false
            var wpEnabled = false
            wallpaperStorageMutex.withLock {
                savedName = withContext(Dispatchers.IO) {
                    decodeAndSaveWallpaperFile(app, uri, filePrefix = "slot_${targetSlot.id}")
                }
                val fileName = savedName ?: return@withLock
                val current = loadStageSchedule()
                val updated = current.copy(
                    slots = current.slots.map { slot ->
                        if (slot.slotId == targetSlot.id) slot.copy(wallpaperFile = fileName) else slot
                    }
                )
                isTargetActive = targetSlot.id == currentCycleOccurrence(updated).slotEnum.id
                wpEnabled = updated.wallpaperScheduleEnabled
                if (isTargetActive) {
                    asistenPrefs.edit().remove(StageSchedulePrefsKeys.PREF_WP_LAST_KEY).apply()
                }
                saveStageSchedule(updated)
                val manualFile = asistenPrefs.getString("asisten_wallpaper_file", null)?.trim()?.takeIf { it.isNotEmpty() }
                withContext(Dispatchers.IO) {
                    val keepFiles = StageScheduleResolver.referencedWallpaperFiles(updated, manualFile)
                    StageWallpaperStorage.cleanupUnusedFiles(File(app.filesDir, "stage_wallpaper"), keepFiles)
                }
            }
            if (savedName == null) {
                showBannerMessage("Gagal memuat gambar wallpaper slot ${targetSlot.label}")
                return@launch
            }
            if (isTargetActive && wpEnabled) {
                evaluateStageSchedule(forceWallpaper = true)
            }
            showBannerMessage("Wallpaper slot ${targetSlot.label} diperbarui")
        }
    }

    fun clearStageScheduleSlotWallpaper(slotId: String) {
        val targetSlot = StageTimeSlot.fromId(slotId) ?: return
        viewModelScope.launch {
            val app = getApplication<Application>()
            var isTargetActive = false
            var wpEnabled = false
            wallpaperStorageMutex.withLock {
                val current = loadStageSchedule()
                val updated = current.copy(
                    slots = current.slots.map { slot ->
                        if (slot.slotId == targetSlot.id) slot.copy(wallpaperFile = null) else slot
                    }
                )
                isTargetActive = targetSlot.id == currentCycleOccurrence(updated).slotEnum.id
                wpEnabled = updated.wallpaperScheduleEnabled
                if (isTargetActive) {
                    asistenPrefs.edit().remove(StageSchedulePrefsKeys.PREF_WP_LAST_KEY).apply()
                }
                saveStageSchedule(updated)
                val manualFile = asistenPrefs.getString("asisten_wallpaper_file", null)?.trim()?.takeIf { it.isNotEmpty() }
                withContext(Dispatchers.IO) {
                    val keepFiles = StageScheduleResolver.referencedWallpaperFiles(updated, manualFile)
                    StageWallpaperStorage.cleanupUnusedFiles(File(app.filesDir, "stage_wallpaper"), keepFiles)
                }
            }
            if (isTargetActive && wpEnabled) {
                evaluateStageSchedule(forceWallpaper = true)
            }
            showBannerMessage("Wallpaper slot ${targetSlot.label} dikembalikan ke default")
        }
    }

    fun setStageScheduleSlotCostume(slotId: String, costumeId: String?) {
        val targetSlot = StageTimeSlot.fromId(slotId) ?: return
        val cleanId = costumeId?.trim()?.takeIf { it.isNotEmpty() }
        val current = loadStageSchedule()
        val updated = current.copy(
            slots = current.slots.map { slot ->
                if (slot.slotId == targetSlot.id) slot.copy(costumeId = cleanId) else slot
            }
        )
        val isTargetActive = targetSlot.id == currentCycleOccurrence(updated).slotEnum.id
        if (isTargetActive) {
            asistenPrefs.edit().remove(StageSchedulePrefsKeys.PREF_COSTUME_LAST_KEY).apply()
            pendingScheduledCostumeSlotKey = null
        }
        saveStageSchedule(updated)
        if (isTargetActive && updated.costumeScheduleEnabled) {
            evaluateStageSchedule(forceCostume = true)
        }
    }

    fun setStageParticleEffect(effectId: String) {
        val cleanEffect = StageParticleEffect.fromIdOrDefault(effectId).id
        val schedule = loadStageSchedule()
        val occurrence = currentCycleOccurrence(schedule)
        val editor = asistenPrefs.edit().putString(StageSchedulePrefsKeys.PREF_PARTICLE_MANUAL, cleanEffect)
        if (schedule.particleScheduleEnabled) {
            editor.putString(StageSchedulePrefsKeys.PREF_PARTICLE_LAST_KEY, occurrence.cycleKey)
        }
        editor.apply()
        val density = displayedStageParticleDensity
        displayedStageParticleEffect = cleanEffect
        _uiState.update {
            it.copy(
                stageParticleEffect = cleanEffect,
                activeScheduleSlotId = occurrence.slotEnum.id
            )
        }
        stageController.setParticle(cleanEffect, density)
    }

    fun setStageParticleDensity(densityId: String) {
        val cleanDensity = StageParticleDensity.fromIdOrDefault(densityId).id
        asistenPrefs.edit().putString(StageSchedulePrefsKeys.PREF_PARTICLE_DENSITY, cleanDensity).apply()
        displayedStageParticleDensity = cleanDensity
        _uiState.update { it.copy(stageParticleDensity = cleanDensity) }
        stageController.setParticle(displayedStageParticleEffect, cleanDensity)
    }

    fun setParticleScheduleEnabled(enabled: Boolean) {
        val updated = loadStageSchedule().copy(particleScheduleEnabled = enabled)
        saveStageSchedule(updated)
        if (enabled) {
            asistenPrefs.edit().remove(StageSchedulePrefsKeys.PREF_PARTICLE_LAST_KEY).apply()
            evaluateStageSchedule(forceParticle = true)
        } else {
            val manualEffect = StageParticleEffect.fromIdOrDefault(
                asistenPrefs.getString(StageSchedulePrefsKeys.PREF_PARTICLE_MANUAL, StageParticleEffect.NONE.id)
            ).id
            displayedStageParticleEffect = manualEffect
            stageController.setParticle(manualEffect, displayedStageParticleDensity)
        }
    }

    fun setStageScheduleSlotParticle(slotId: String, effectId: String?) {
        val targetSlot = StageTimeSlot.fromId(slotId) ?: return
        val cleanEffect = StageParticleEffect.fromIdOrNull(effectId)?.id
        val current = loadStageSchedule()
        val updated = current.copy(
            slots = current.slots.map { slot ->
                if (slot.slotId == targetSlot.id) slot.copy(particleEffect = cleanEffect) else slot
            }
        )
        val isTargetActive = targetSlot.id == currentCycleOccurrence(updated).slotEnum.id
        if (isTargetActive) {
            asistenPrefs.edit().remove(StageSchedulePrefsKeys.PREF_PARTICLE_LAST_KEY).apply()
        }
        saveStageSchedule(updated)
        if (isTargetActive && updated.particleScheduleEnabled) {
            evaluateStageSchedule(forceParticle = true)
        }
    }

    private fun isCostumeSwitchBlocked(): Boolean {
        val st = _uiState.value
        return st.isCallModeActive || st.isSpeaking || st.isThinking
    }

    private fun loadStageSchedule(): StageScheduleConfig =
        StageScheduleCodec.decode(asistenPrefs.getString(StageSchedulePrefsKeys.PREF_SCHEDULE_JSON, null))

    private fun saveStageSchedule(config: StageScheduleConfig) {
        val normalized = StageScheduleCodec.normalize(config)
        asistenPrefs.edit()
            .putString(StageSchedulePrefsKeys.PREF_SCHEDULE_JSON, StageScheduleCodec.encode(normalized))
            .apply()
        val occurrence = currentCycleOccurrence(normalized)
        _uiState.update {
            it.copy(
                stageSchedule = normalized,
                activeScheduleSlotId = occurrence.slotEnum.id
            )
        }
        syncStageScheduleTicker()
    }

    private fun currentCycleOccurrence(schedule: StageScheduleConfig): ResolvedSlotOccurrence {
        val nowTime = LocalTime.now()
        val nowMinuteOfDay = nowTime.hour * 60 + nowTime.minute
        return StageScheduleResolver.resolveActiveSlotOccurrence(
            nowDate = LocalDate.now(),
            nowMinuteOfDay = nowMinuteOfDay,
            config = schedule
        )
    }

    private fun applyScheduledCostume(costumeId: String, available: List<CostumeOption>) {
        if (available.isEmpty()) return
        val target = available.firstOrNull { it.id == costumeId } ?: available.first()
        if (_uiState.value.remCostume == target.id) return
        if (pendingDescribeCostumeId != target.id) {
            pendingDescribeCostumeId = null
            pendingDescribeIsAuto = false
        }
        _uiState.update {
            it.copy(
                remCostume = target.id,
                isModelReady = false,
                modelError = null
            )
        }
        stageController.setCostume(
            costume = target.id,
            modelUrl = if (target.isBuiltIn) null else target.versionedModelUrl()
        )
    }

    private fun evaluateStageSchedule(
        forceWallpaper: Boolean = false,
        forceCostume: Boolean = false,
        forceParticle: Boolean = false
    ) {
        val app = getApplication<Application>()
        val schedule = loadStageSchedule()
        val occurrence = currentCycleOccurrence(schedule)
        if (_uiState.value.activeScheduleSlotId != occurrence.slotEnum.id || _uiState.value.stageSchedule != schedule) {
            _uiState.update {
                it.copy(
                    stageSchedule = schedule,
                    activeScheduleSlotId = occurrence.slotEnum.id
                )
            }
        }

        if (schedule.wallpaperScheduleEnabled) {
            val wpOverrideKey = asistenPrefs.getString(StageSchedulePrefsKeys.PREF_WP_LAST_KEY, null)
            if (forceWallpaper || StageScheduleResolver.shouldApplyScheduledChange(true, occurrence.cycleKey, wpOverrideKey)) {
                val wallpaperDir = File(app.filesDir, "stage_wallpaper")
                val existingFiles = StageWallpaperStorage.listExistingFileNames(wallpaperDir)
                val rawManual = asistenPrefs.getString("asisten_wallpaper_file", null)?.trim()?.takeIf { it.isNotEmpty() }
                val effectiveWp = StageScheduleResolver.resolveEffectiveWallpaperFile(
                    slotWallpaper = occurrence.slot.wallpaperFile,
                    manualWallpaper = rawManual,
                    existingFiles = existingFiles
                )
                if (effectiveWp != displayedStageWallpaperFile) {
                    displayedStageWallpaperFile = effectiveWp
                    applyStageWallpaperToController(effectiveWp, _uiState.value.stageWallpaperDim)
                }
            }
        }

        if (schedule.costumeScheduleEnabled) {
            val costumeOverrideKey = asistenPrefs.getString(StageSchedulePrefsKeys.PREF_COSTUME_LAST_KEY, null)
            if (forceCostume || StageScheduleResolver.shouldApplyScheduledChange(true, occurrence.cycleKey, costumeOverrideKey)) {
                if (isCostumeSwitchBlocked()) {
                    pendingScheduledCostumeSlotKey = occurrence.cycleKey
                } else {
                    pendingScheduledCostumeSlotKey = null
                    val options = _uiState.value.availableCostumes.ifEmpty { costumeStore.listCostumeOptions() }
                    val manualPref = asistenPrefs.getString(
                        CostumePrefsKeys.PREF_ACTIVE_COSTUME,
                        CostumePrefsKeys.COSTUME_MAID_ID
                    ) ?: CostumePrefsKeys.COSTUME_MAID_ID
                    val effectiveId = StageScheduleResolver.resolveEffectiveCostumeId(
                        slotCostumeId = occurrence.slot.costumeId,
                        manualCostumeId = manualPref,
                        availableIds = options.mapTo(mutableSetOf()) { it.id }
                    )
                    applyScheduledCostume(effectiveId, options)
                }
            } else {
                pendingScheduledCostumeSlotKey = null
            }
        } else if (pendingScheduledCostumeSlotKey == MANUAL_COSTUME_RESTORE_KEY) {
            if (!isCostumeSwitchBlocked()) {
                pendingScheduledCostumeSlotKey = null
                val options = _uiState.value.availableCostumes.ifEmpty { costumeStore.listCostumeOptions() }
                val manualPref = asistenPrefs.getString(
                    CostumePrefsKeys.PREF_ACTIVE_COSTUME,
                    CostumePrefsKeys.COSTUME_MAID_ID
                ) ?: CostumePrefsKeys.COSTUME_MAID_ID
                val target = options.firstOrNull { it.id == manualPref } ?: options.first()
                applyScheduledCostume(target.id, options)
            }
        } else {
            pendingScheduledCostumeSlotKey = null
        }

        if (schedule.particleScheduleEnabled) {
            val particleOverrideKey = asistenPrefs.getString(StageSchedulePrefsKeys.PREF_PARTICLE_LAST_KEY, null)
            if (forceParticle || StageScheduleResolver.shouldApplyScheduledChange(true, occurrence.cycleKey, particleOverrideKey)) {
                val manualEffect = StageParticleEffect.fromIdOrDefault(
                    asistenPrefs.getString(StageSchedulePrefsKeys.PREF_PARTICLE_MANUAL, StageParticleEffect.NONE.id)
                ).id
                val effectiveEffect = StageScheduleResolver.resolveEffectiveParticleEffect(
                    slotEffect = occurrence.slot.particleEffect,
                    manualEffect = manualEffect
                )
                if (effectiveEffect != displayedStageParticleEffect) {
                    displayedStageParticleEffect = effectiveEffect
                    stageController.setParticle(effectiveEffect, displayedStageParticleDensity)
                }
            }
        }
    }

    private fun syncStageScheduleTicker() {
        val schedule = _uiState.value.stageSchedule
        val shouldRun = isForeground && (
            schedule.wallpaperScheduleEnabled ||
                schedule.costumeScheduleEnabled ||
                schedule.particleScheduleEnabled
            )
        if (!shouldRun) {
            stageScheduleTickerJob?.cancel()
            stageScheduleTickerJob = null
            return
        }
        if (stageScheduleTickerJob?.isActive == true) return
        stageScheduleTickerJob = viewModelScope.launch {
            while (isForeground) {
                delay(60_000L)
                evaluateStageSchedule()
            }
        }
    }

    private fun decodeAndSaveWallpaperFile(
        app: Application,
        uri: Uri,
        filePrefix: String = "manual"
    ): String? {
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
            val safePrefix = filePrefix.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { "manual" }
            val newName = "${safePrefix}_${System.currentTimeMillis()}.jpg"
            val outFile = File(dir, newName)
            FileOutputStream(outFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            finalBitmap.recycle()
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

    fun setTwsAssistDirectCallEnabled(enabled: Boolean) {
        asistenPrefs.edit()
            .putBoolean(AssistCallLaunchPolicy.PREF_TWS_ASSIST_DIRECT_CALL, enabled)
            .apply()
        _uiState.update { it.copy(twsAssistDirectCallEnabled = enabled) }
        showBannerMessage(
            if (enabled) "Ketuk asisten TWS akan langsung membuka Mode Telepon"
            else "Ketuk asisten TWS kembali membuka overlay Tanya Rem"
        )
    }

    fun setCallBackgroundEnabled(enabled: Boolean) {
        asistenPrefs.edit().putBoolean("asisten_call_background_enabled", enabled).apply()
        _uiState.update { it.copy(callBackgroundEnabled = enabled) }
        if (_uiState.value.isCallModeActive) {
            if (enabled) {
                RemCallServiceHost.start(getApplication())
            } else {
                RemCallServiceHost.stop(getApplication())
            }
        }
        showBannerMessage(
            if (enabled) "Mode Telepon akan tetap berjalan saat layar HP mati"
            else "Mode Telepon kembali ke mode normal (hanya saat layar menyala)"
        )
    }

    fun setCallTwsMicMode(mode: TwsMicMode) {
        asistenPrefs.edit().putString("asisten_call_tws_mic_mode", mode.key).apply()
        audioManager.setCallTwsMicMode(mode)
        _uiState.update { it.copy(callTwsMicMode = mode) }
    }

    fun setCallSttMode(mode: CallSttMode) {
        asistenPrefs.edit().putString("asisten_call_stt_mode", mode.key).apply()
        _uiState.update { it.copy(callSttMode = mode) }
    }

    fun toggleCallHandsFreeBargeIn() {
        callAudioLoopController.toggleHandsFreeBargeIn()
    }

    fun flushCallPendingTurnNow() {
        callAudioLoopController.flushPendingTurnNow()
    }

    fun setToolCallMode(mode: ToolCallMode) {
        asistenPrefs.edit().putString("asisten_tool_call_mode", mode.key).apply()
        _uiState.update { it.copy(toolCallMode = mode) }
    }

    fun setMaxTokensPreset(preset: MaxTokensPreset) {
        asistenPrefs.edit().putInt("asisten_max_tokens_preset", preset.tokens).apply()
        _uiState.update { it.copy(maxTokensPreset = preset) }
    }

    fun setReasoningEffortPreset(preset: ReasoningEffortPreset) {
        asistenPrefs.edit().putString("asisten_reasoning_effort_preset", preset.key).apply()
        _uiState.update { it.copy(reasoningEffortPreset = preset) }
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
        runLocalPiperVoiceTest(bilingual = false)
    }

    fun testLocalPiperBilingualVoice() {
        runLocalPiperVoiceTest(bilingual = true)
    }

    private fun runLocalPiperVoiceTest(bilingual: Boolean) {
        if (_uiState.value.isTestingTts || _uiState.value.isImportingLocalPiper) return
        _uiState.update {
            it.copy(
                isTestingTts = true,
                localPiperTestStatusOk = false,
                localPiperTestMessage = if (bilingual) "Menguji Piper Dwibahasa (ID + EN)…" else "Menguji Piper Lokal…",
                localPiperError = null
            )
        }
        viewModelScope.launch {
            try {
                val res = audioManager.playLocalPiperTestSample(
                    profileName = _uiState.value.profileName,
                    bilingual = bilingual
                )
                res.onSuccess {
                    val msg = if (bilingual) {
                        "Piper Lokal dwibahasa aktif (ID + EN)"
                    } else {
                        "Piper Lokal aktif (Indonesia (id))"
                    }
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
            refreshMemoryProfile(force = false)
        }
    }

    fun editMemory(id: Long, category: String, factValue: String) {
        val cleanVal = factValue.trim().take(180)
        if (cleanVal.isEmpty()) return
        val cleanCat = category.trim().lowercase().ifBlank { "catatan" }
        viewModelScope.launch {
            userMemoryDao.updateMemoryContent(
                id = id,
                category = cleanCat,
                factValue = cleanVal,
                confidence = 1.0f
            )
            showBannerMessage("Fakta memori diperbarui")
            refreshMemoryProfile(force = false)
        }
    }

    fun setMemoryDeprecated(id: Long, deprecated: Boolean) {
        viewModelScope.launch {
            if (deprecated) {
                userMemoryDao.deprecateById(id)
                showBannerMessage("Fakta ditandai usang")
            } else {
                userMemoryDao.restoreById(id)
                showBannerMessage("Fakta dipulihkan menjadi aktif")
            }
            refreshMemoryProfile(force = false)
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch {
            userMemoryDao.deleteById(id)
            refreshMemoryProfile(force = false)
        }
    }

    fun deleteSummary(id: Long) {
        viewModelScope.launch {
            userMemoryDao.deleteSummaryById(id)
            refreshMemoryProfile(force = false)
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

    private fun readStoredMemoryProfile(): MemoryProfileData {
        val raw = asistenPrefs.getString("asisten_memory_profile_json", null)
        return if (!raw.isNullOrBlank()) {
            runCatching { DailyOsHelpers.json.decodeFromString<MemoryProfileData>(raw) }
                .getOrElse { _uiState.value.memoryProfile }
        } else {
            _uiState.value.memoryProfile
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
            val allSummaries = userMemoryDao.getLatestSummaries(MemoryClient.MAX_PROFILE_SOURCE_SUMMARIES)
            if (allMemories.isEmpty() && allSummaries.isEmpty()) {
                clearMemoryProfile(showBanner = false)
                return@launch
            }
            val current = readStoredMemoryProfile()
            if (!force && MemoryClient.shouldSkipAutoProfileRefresh(current, System.currentTimeMillis())) {
                return@launch
            }
            _uiState.update { it.copy(isSynthesizingMemoryProfile = true) }
            try {
                val res = memoryClient.synthesizeProfileSummaryResult(allMemories, allSummaries)
                res.onSuccess { synthesized ->
                    if (!force && readStoredMemoryProfile().manuallyEdited) {
                        return@onSuccess
                    }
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
        val cleanTitle = title.trim().take(MemoryClient.MAX_PROFILE_SECTION_TITLE_CHARS)
        val cleanBody = body.trim().take(MemoryClient.MAX_PROFILE_SECTION_BODY_CHARS)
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

    fun mergeKgNodes(sourceNodeId: Long, destinationNodeId: Long, reason: String = "") {
        if (sourceNodeId == destinationNodeId) {
            showBannerMessage("Simpul sumber dan tujuan tidak boleh sama")
            return
        }
        viewModelScope.launch {
            val src = kgDao.getNodeById(sourceNodeId)
            val dst = kgDao.getNodeById(destinationNodeId)
            if (src == null || dst == null) {
                showBannerMessage("Simpul tidak ditemukan")
                return@launch
            }
            if (src.nodeType == "SELF") {
                showBannerMessage("Simpul pusat SELF tidak dapat digabung ke simpul lain")
                return@launch
            }
            val ok = kgRepository.mergeNodes(
                sourceTarget = src.nodeKey,
                destinationTarget = dst.nodeKey,
                reason = reason.trim()
            )
            if (ok) {
                showBannerMessage("Simpul '${src.label}' digabung ke '${dst.label}'")
            } else {
                showBannerMessage("Gagal menggabung simpul")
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

    suspend fun buildStressTestSnapshot(bookIdOverride: Long? = null): com.ecosystemku.assistant.domain.stresstest.StressTestSnapshot {
        val subCtx = subAppSnapshotLoader.loadContext()
        val kronikEntries = withContext(Dispatchers.IO) { db.kronikDao().getVisibleEntries(200) }
        val kgTriples = withContext(Dispatchers.IO) { kgRepository.getActiveTriples(40) }
        return com.ecosystemku.assistant.domain.stresstest.StressTestSnapshot(
            today = LocalDate.now(),
            currentBookId = bookIdOverride ?: subCtx.cuciMoneyState.currentBookId,
            books = subCtx.cuciMoneyState.books,
            accounts = subCtx.cuciMoneyState.accounts,
            transactions = subCtx.cuciMoneyState.transactions,
            masterBudgets = subCtx.cuciMoneyState.masterBudgets,
            wishlists = subCtx.cuciMoneyState.wishlists,
            habits = subCtx.dailyOsState.habits,
            todos = subCtx.dailyOsState.todos,
            ideas = subCtx.idekuState.ideas,
            kontenItems = subCtx.kontenKuState.items,
            kronikEntries = kronikEntries,
            kgTriples = kgTriples
        )
    }

    fun startStressTestHandoffSession(
        report: com.ecosystemku.assistant.domain.stresstest.StressTestReport,
        scenario: com.ecosystemku.assistant.domain.stresstest.StressTestScenario
    ): Boolean {
        if (_uiState.value.isThinking) {
            showBannerMessage("Tunggu Rem selesai menjawab dulu sebelum membuka sesi baru")
            return false
        }
        val cleanTitle = scenario.title.trim().take(36).ifBlank { "Keputusan" }
        val formatted = com.ecosystemku.assistant.domain.stresstest.FutureStressTestEngine.formatForLlm(report)
        val starterText = buildString {
            append("Rem, aku baru menjalankan simulasi Uji Dampak untuk keputusan \"$cleanTitle\". ")
            append("Berikut hasil hitungan deterministik dari data lokalku:\n\n")
            append(formatted)
            append("\n\nMenurutmu bagaimana putusan paling bijak dan langkah konkretnya?")
        }
        return startGuidedSession(
            sessionTitle = "Stress Test: $cleanTitle",
            starterText = starterText,
            initialActiveSkills = listOf(RemSkillSelector.SKILL_STRESS_TEST)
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
            val nextSort = dailyOsDao.getMaxTodoSortOrder() + 1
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
            subAppActions.cancelKronikSaveJob()
            kronikDao.clearAll()
            kronikExtraQuarters.value = 0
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

    private fun readCuciPrefsSnapshot(): CuciMoneyPrefsSnapshot {
        val bookId = cuciPrefs.getLong("cm_book_id", 1L)
        val vis = cuciPrefs.getBoolean("cm_vis", true)
        val collapsed = cuciPrefs.getBoolean("cm_budget_collapsed", false)
        val lastAccRaw = cuciPrefs.getString("cm_last_acc", "{}").orEmpty()
        val lastAccMap = runCatching {
            CuciMoneyHelpers.json.decodeFromString<Map<Long, Long>>(lastAccRaw)
        }.getOrDefault(emptyMap())
        val cardStylesRaw = cuciPrefs.getString("cm_card_styles", "{}").orEmpty()
        val cardStylesMap = runCatching {
            CuciMoneyHelpers.json.decodeFromString<Map<Long, String>>(cardStylesRaw)
        }.getOrDefault(emptyMap())

        return CuciMoneyPrefsSnapshot(
            currentBookId = bookId,
            visibility = vis,
            budgetCollapsed = collapsed,
            lastAccByBook = lastAccMap,
            cardStyles = cardStylesMap
        )
    }

    private fun refreshCuciPrefsIntoState() {
        cuciPrefsFlow.value = readCuciPrefsSnapshot()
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
                .putString("cm_card_styles", "{}")
                .apply()
            refreshCuciPrefsIntoState()
            showBannerMessage("Data CuciMoney+ berhasil direset")
        }
    }

    private fun readIdekuPrefsSnapshot(): IdekuPrefsSnapshot {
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

        return IdekuPrefsSnapshot(
            categories = cats,
            viewMode = viewMode
        )
    }

    private fun refreshIdekuPrefsIntoState() {
        idekuPrefsFlow.value = readIdekuPrefsSnapshot()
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

    private fun readDailyOsPrefsSnapshot(): DailyOsPrefsSnapshot {
        val dark = dailyOsPrefs.getBoolean("do_dark_theme", false)
        val doneOpen = dailyOsPrefs.getBoolean("do_done_open", true)
        val notifHabit = dailyOsPrefs.getString("do_notif_habit", "07:00") ?: "07:00"
        val notifTodo = dailyOsPrefs.getString("do_notif_todo", "15:00") ?: "15:00"
        val memDate = dailyOsPrefs.getString("do_memory_date", "") ?: ""
        val memRaw = dailyOsPrefs.getString("do_coach_memory", null)
        val mem = if (!memRaw.isNullOrBlank()) {
            runCatching { DailyOsHelpers.json.decodeFromString<DailyOsCoachMemoryDto>(memRaw) }.getOrNull()
        } else null

        return DailyOsPrefsSnapshot(
            isDarkTheme = dark,
            doneSectionOpen = doneOpen,
            notifHabitTime = notifHabit,
            notifTodoTime = notifTodo,
            memoryDate = memDate,
            coachMemory = mem
        )
    }

    private fun refreshDailyOsPrefsIntoState() {
        dailyOsPrefsFlow.value = readDailyOsPrefsSnapshot()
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
            subAppActions.cancelKronikSaveJob()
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
                .putString("cm_card_styles", "{}")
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

    suspend fun buildEcosystemZipBytes(): ByteArray = cloudBackupDelegate.buildEcosystemZipBytes()

    suspend fun importEcosystemZipBytes(
        zipBytes: ByteArray,
        replaceAll: Boolean,
        linkkuPin: String? = null
    ): EcosystemZipImportResult =
        cloudBackupDelegate.importEcosystemZipBytes(zipBytes, replaceAll, linkkuPin)

    suspend fun connectGoogleDrive(): CloudAuthResult = cloudBackupDelegate.connectGoogleDrive()

    suspend fun handleGoogleDriveAuthIntent(data: Intent?): CloudAuthResult =
        cloudBackupDelegate.handleGoogleDriveAuthIntent(data)

    fun disconnectGoogleDrive() = cloudBackupDelegate.disconnectGoogleDrive()

    suspend fun refreshCloudRemoteInfo() = cloudBackupDelegate.refreshCloudRemoteInfo()

    suspend fun backupToCloudNow(): String = cloudBackupDelegate.backupToCloudNow()

    suspend fun prepareCloudRestore(): CloudRestoreFetchResult = cloudBackupDelegate.prepareCloudRestore()

    fun decryptCloudBytesWithPassphrase(encryptedBytes: ByteArray, passphrase: String): Result<ByteArray> =
        cloudBackupDelegate.decryptCloudBytesWithPassphrase(encryptedBytes, passphrase)

    fun setCloudAutoSchedule(schedule: String, wifiOnly: Boolean) =
        cloudBackupDelegate.setCloudAutoSchedule(schedule, wifiOnly)

    fun setCloudPassphrase(passphrase: String) = cloudBackupDelegate.setCloudPassphrase(passphrase)

    private fun checkAndRefreshCoachMemoryInBackground() {
        val prefs = dailyOsPrefsFlow.value
        val today = DailyOsHelpers.todayStr()
        val needsUpdate = prefs.coachMemory == null || prefs.memoryDate.isBlank() || runCatching {
            ChronoUnit.DAYS.between(LocalDate.parse(prefs.memoryDate), LocalDate.parse(today)) >= 3L
        }.getOrDefault(true)
        if (!needsUpdate) return

        viewModelScope.launch {
            val habits = withContext(Dispatchers.IO) { dailyOsDao.getAllHabits() }
            if (habits.none { !it.archived }) return@launch
            val stats = DailyOsHelpers.getHabitStats30Days(habits, today)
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

    fun createDailyOsActions(): DailyOsActions = subAppActions.createDailyOsActions()

    fun createIdekuActions(): IdekuActions = subAppActions.createIdekuActions()

    fun createCuciMoneyActions(): CuciMoneyActions = subAppActions.createCuciMoneyActions()

    private fun readLinkkuPrefsSnapshot(): LinkkuPrefsSnapshot {
        val hasPin = !linkkuPrefs.getString("lk_pin", null).isNullOrBlank()
        val extraNormal = LinkkuHelpers.parseTags(linkkuPrefs.getString("lk_tags_normal", "[]").orEmpty())
        val extraPriv = LinkkuHelpers.parseTags(linkkuPrefs.getString("lk_tags_priv", "[]").orEmpty())
        return LinkkuPrefsSnapshot(
            hasPin = hasPin,
            extraTagsNormal = extraNormal,
            extraTagsPriv = extraPriv
        )
    }

    private fun refreshLinkkuPrefsIntoState() {
        linkkuPrefsFlow.value = readLinkkuPrefsSnapshot()
    }

    fun createLinkkuActions(): LinkkuActions = subAppActions.createLinkkuActions()

    fun dismissKronikBanner() {
        _uiState.update { it.copy(kronikBannerMessage = null) }
    }

    fun consumeOpenApp() {
        _uiState.update { it.copy(pendingOpenApp = null) }
    }

    fun createKronikActions(): KronikActions = subAppActions.createKronikActions()

    fun createKontenKuActions(): KontenKuActions = subAppActions.createKontenKuActions()

    suspend fun generateKontenHookVariations(item: ContentItemEntity): Result<List<HookVariationOption>> {
        val profile = withContext(Dispatchers.IO) { kontenKuDao.getProfileOnce() } ?: ContentProfileEntity()
        return kontenKuAiClient.generateHookVariations(item, profile)
    }

    suspend fun repurposeKontenContent(
        item: ContentItemEntity,
        targetPlatform: String,
        targetFormat: String
    ): Result<RepurposeDraftResult> {
        val profile = withContext(Dispatchers.IO) { kontenKuDao.getProfileOnce() } ?: ContentProfileEntity()
        return kontenKuAiClient.repurposeContent(
            item = item,
            targetPlatform = targetPlatform,
            targetFormat = targetFormat,
            profile = profile
        )
    }

    suspend fun planKontenWeeklySchedule(
        unscheduled: List<ContentItemEntity>,
        weekStartDate: String
    ): Result<List<PlannedScheduleSuggestion>> {
        val profile = withContext(Dispatchers.IO) { kontenKuDao.getProfileOnce() } ?: ContentProfileEntity()
        return kontenKuAiClient.planWeeklySchedule(
            unscheduled = unscheduled,
            weekStartDate = weekStartDate,
            profile = profile
        )
    }

    suspend fun suggestKontenPillars(nicheHint: String): Result<List<String>> {
        val profile = withContext(Dispatchers.IO) { kontenKuDao.getProfileOnce() } ?: ContentProfileEntity()
        return kontenKuAiClient.suggestPillars(nicheHint, profile)
    }

    // ── Ambient Sound Mixer (Foreground Service via AmbientPlaybackController) ──
    fun executeAmbientCommand(query: String, durationMinutes: Int?) {
        ambientController.executeCommand(query, durationMinutes)
    }

    fun stopAmbientPlayback() {
        ambientController.stopPlayback(showBanner = true)
    }

    fun toggleAmbientPlaying() = ambientController.togglePlaying()

    fun setAmbientChannelVolume(channelId: String, volume: Float) =
        ambientController.setChannelVolume(channelId, volume)

    fun applyAmbientPreset(preset: AmbientMixPreset) = ambientController.applyPreset(preset)

    fun saveCustomAmbientMix(name: String) = ambientController.saveCustomMix(name)

    fun deleteCustomAmbientMix(mixId: String) = ambientController.deleteCustomMix(mixId)

    fun setAmbientTimerMinutes(minutes: Int) = ambientController.setTimerMinutes(minutes)

    fun resetAmbientVolumes() = ambientController.resetVolumes()

    fun importCustomAmbientMusic(uri: Uri) {
        val app = getApplication<Application>()
        ambientController.importCustomMusic(uri) { resolveDisplayNameFromUri(app, it) }
    }

    fun clearCustomAmbientMusic() = ambientController.clearCustomMusic()

    fun setForegroundActive(active: Boolean) {
        isForeground = active
        _isForegroundFlow.value = active
        val inCall = _uiState.value.isCallModeActive
        syncStageActive()
        syncStageScheduleTicker()
        if (!active) {
            idleTimerJob?.cancel()
            idleTimerJob = null
            hideIdleBubble()
            if (!inCall) {
                audioManager.stop()
            }
            com.ecosystemku.assistant.widgets.RemWidgetUpdater.refreshAll(getApplication())
        } else {
            evaluateStageSchedule()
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
        val wasActive = isAsistenTabActive
        isAsistenTabActive = active
        val inCall = _uiState.value.isCallModeActive
        syncStageActive()
        if (active && !wasActive && _uiState.value.isListeningMiniBarHidden) {
            _uiState.update { it.copy(isListeningMiniBarHidden = false) }
        }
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
            evaluateStageSchedule()
            resetIdleTimer()
        }
    }

    fun startCallMode() {
        if (_uiState.value.isCallModeActive) return
        if (!ApiKeyStore.isLlmConfigured(getApplication())) {
            _uiState.update {
                it.copy(errorMessage = "LLM belum diatur. Isi Base URL, Model, & API Key di Setelan.")
            }
            return
        }
        cancelGeneration()
        idleTimerJob?.cancel()
        idleTimerJob = null
        hideIdleBubble()

        stageController.setActive(false)
        ambientController.setCallModeActive(true)
        audioManager.setCallTwsMicMode(_uiState.value.callTwsMicMode)
        audioManager.enterCallMode(preferSpeakerWhenNoExternal = true)
        if (_uiState.value.callBackgroundEnabled) {
            RemCallServiceHost.start(getApplication())
        }
        val initialRoute = audioManager.callAudioRoute.value
        _uiState.update {
            it.copy(
                isCallModeActive = true,
                isCallMicMuted = false,
                callAudioRoute = initialRoute,
                isCallSpeakerOn = initialRoute == CallAudioRoute.SPEAKER,
                isCallAudioBusy = false,
                callEngineLabel = audioManager.getCallEngineLabel()
            )
        }
        if (_uiState.value.isMuted) {
            showBannerMessage("Suara TTS Rem sedang dibisukan — nyalakan ikon speaker di chat agar Rem bersuara")
        }
    }

    fun endCallMode() {
        RemCallServiceHost.stop(getApplication())
        if (!_uiState.value.isCallModeActive) return
        pendingEndCallJob?.cancel()
        pendingEndCallJob = null
        activeCallAssistantMsgId = null
        activeCallFullReply = ""
        cancelGeneration()
        audioManager.exitCallMode()
        _uiState.update {
            it.copy(
                isCallModeActive = false,
                isCallMicMuted = false,
                isCallAudioBusy = false
            )
        }
        syncStageActive()
        resetIdleTimer()
        flushPendingCostumeSwitch()
        ambientController.setCallModeActive(false)
    }

    fun toggleCallMicMute() {
        if (!_uiState.value.isCallModeActive) return
        _uiState.update { it.copy(isCallMicMuted = !it.isCallMicMuted) }
    }

    fun toggleCallSpeaker() {
        if (!_uiState.value.isCallModeActive) return
        audioManager.toggleCallOutputRoute()
    }

    fun handleMediaControlCommand(command: String) {
        val statusMsg = RemMediaControllerHost.handleMediaControlCommand(command)
        showBannerMessage(statusMsg)
    }

    fun scheduleEndCallAfterSpeech() {
        if (!_uiState.value.isCallModeActive) return
        pendingEndCallJob?.cancel()
        pendingEndCallJob = viewModelScope.launch {
            delay(350L)
            val deadline = System.currentTimeMillis() + 8_000L
            while (_uiState.value.isCallModeActive && System.currentTimeMillis() < deadline) {
                val st = _uiState.value
                if (!st.isThinking && !st.isSpeaking && !st.isCallAudioBusy) {
                    break
                }
                delay(180L)
            }
            delay(220L)
            if (_uiState.value.isCallModeActive) {
                endCallMode()
            }
        }
    }

    fun bargeInCall() {
        if (!_uiState.value.isCallModeActive) return
        pendingEndCallJob?.cancel()
        pendingEndCallJob = null
        val prevMsgId = activeCallAssistantMsgId
        val prevFullReply = activeCallFullReply
        val wasAudioBusy = _uiState.value.isSpeaking || _uiState.value.isCallAudioBusy
        val spokenSoFar = audioManager.getSpokenTextSnapshot()
        activeCallAssistantMsgId = null
        activeCallFullReply = ""
        cancelGeneration()
        if (prevMsgId != null &&
            !_uiState.value.isTemporaryChat &&
            wasAudioBusy &&
            spokenSoFar.isNotBlank() &&
            prevFullReply.isNotBlank() &&
            spokenSoFar.length < (prevFullReply.length * 0.90).toInt()
        ) {
            val truncated = CallBargeInVadHelpers.buildInterruptedAssistantContent(spokenSoFar)
            viewModelScope.launch {
                runCatching { chatDao.updateContent(prevMsgId, truncated) }
            }
        }
        _uiState.update {
            it.copy(
                isCallMicMuted = false,
                isCallAudioBusy = false
            )
        }
    }

    fun sendCallMessage(spokenText: String) {
        val st = _uiState.value
        if (!st.isCallModeActive || st.isThinking || st.isSpeaking || st.isCallAudioBusy) return
        pendingEndCallJob?.cancel()
        pendingEndCallJob = null
        activeCallAssistantMsgId = null
        activeCallFullReply = ""
        sendMessageInternal(overrideText = spokenText, isCallMode = true)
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
                if (pendingListeningAfterUpload) {
                    pendingListeningAfterUpload = false
                    val commandText = _inputText.value.trim().ifBlank { ListeningCommandHelper.COMMAND_LISTENING_BOOK }
                    _inputText.value = ""
                    persistUserMessageWithoutLlm(commandText, saved)
                    startListeningBook(saved.first())
                } else {
                    _uiState.update { state ->
                        val merged = (state.pendingAttachments + saved).distinct()
                        state.copy(pendingAttachments = merged)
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

    fun openListeningPlayer() {
        if (RemMediaControllerHost.state.value.isActive) {
            _uiState.update { it.copy(showListeningPlayer = true) }
        }
    }

    fun minimizeListeningPlayer() {
        _uiState.update { it.copy(showListeningPlayer = false) }
    }

    fun hideListeningMiniBarTemporarily() {
        _uiState.update { it.copy(isListeningMiniBarHidden = true) }
    }

    fun showListeningMiniBar() {
        _uiState.update { it.copy(isListeningMiniBarHidden = false) }
    }

    fun toggleListeningPlayPause() = RemMediaControllerHost.togglePlayPause()

    fun nextListeningSection() = RemMediaControllerHost.nextSection()

    fun previousListeningSection() = RemMediaControllerHost.previousSection()

    fun stepListeningSentence(delta: Int) = RemMediaControllerHost.stepSentence(delta)

    fun seekListeningFraction(fraction: Float) = RemMediaControllerHost.seekToFraction(fraction)

    fun seekListeningSection(index: Int) = RemMediaControllerHost.seekToSection(index)

    fun cycleListeningSpeed() {
        val next = DocumentBookPlayerHelpers.nextSpeedPreset(RemMediaControllerHost.state.value.playbackSpeed)
        RemMediaControllerHost.setSpeed(next)
    }

    fun toggleMusicShuffle() = RemMediaControllerHost.toggleShuffle()

    fun cycleMusicRepeatMode() = RemMediaControllerHost.cycleRepeatMode()

    fun selectListeningSleepTimer(preset: SleepTimerPreset) = RemMediaControllerHost.setSleepTimer(preset)

    fun stopAndDismissListeningPlayer() {
        RemMediaControllerHost.stopAndClear()
        _uiState.update { it.copy(showListeningPlayer = false, isListeningMiniBarHidden = false) }
    }

    fun openMusicPickerSheet() {
        loadMusicPickerSheet(forceRefresh = false)
    }

    fun refreshMusicLibrary() {
        loadMusicPickerSheet(forceRefresh = true)
    }

    private fun loadMusicPickerSheet(forceRefresh: Boolean) {
        val app = getApplication<Application>()
        val hasFolder = LocalMusicRepository.hasLinkedMusicFolder(app)
        val folderLabel = if (hasFolder) LocalMusicRepository.getLinkedMusicFolderLabel(app) else null
        _uiState.update {
            it.copy(
                showMusicPickerSheet = true,
                musicPickerNeedsPermission = !hasFolder,
                linkedMusicFolderName = folderLabel,
                musicLibraryTracks = if (hasFolder) it.musicLibraryTracks else emptyList(),
                musicLibraryFolders = if (hasFolder) it.musicLibraryFolders else emptyList(),
                isLoadingMusicLibrary = hasFolder
            )
        }
        if (hasFolder) {
            viewModelScope.launch {
                val snapshot = LocalMusicRepository.queryLibrary(app, forceRefresh = forceRefresh)
                val stillLinked = LocalMusicRepository.hasLinkedMusicFolder(app)
                _uiState.update {
                    it.copy(
                        musicLibraryTracks = snapshot.tracks,
                        musicLibraryFolders = snapshot.folders,
                        musicPickerNeedsPermission = !stillLinked,
                        linkedMusicFolderName = if (stillLinked) LocalMusicRepository.getLinkedMusicFolderLabel(app) else null,
                        isLoadingMusicLibrary = false
                    )
                }
            }
        }
    }

    fun dismissMusicPickerSheet() {
        _uiState.update { it.copy(showMusicPickerSheet = false) }
    }

    fun onMusicFolderPicked(treeUri: Uri) {
        val app = getApplication<Application>()
        val label = LocalMusicRepository.saveLinkedMusicFolder(app, treeUri)
        val pendingQuery = pendingMusicQueryAfterPermission
        pendingMusicQueryAfterPermission = null
        showBannerMessage("Folder musik aktif: $label")
        if (pendingQuery != null) {
            playLocalMusicByQuery(pendingQuery)
            return
        }
        loadMusicPickerSheet(forceRefresh = true)
    }

    fun unlinkMusicFolder() {
        LocalMusicRepository.clearLinkedMusicFolder(getApplication())
        pendingMusicQueryAfterPermission = null
        _uiState.update {
            it.copy(
                musicLibraryTracks = emptyList(),
                musicLibraryFolders = emptyList(),
                musicPickerNeedsPermission = true,
                linkedMusicFolderName = null,
                isLoadingMusicLibrary = false
            )
        }
        showBannerMessage("Izin folder musik dilepas")
    }

    fun onAudioPermissionGranted() {
        val pendingQuery = pendingMusicQueryAfterPermission
        pendingMusicQueryAfterPermission = null
        if (pendingQuery != null) {
            playLocalMusicByQuery(pendingQuery)
            return
        }
        if (_uiState.value.showMusicPickerSheet) {
            openMusicPickerSheet()
        }
    }

    fun playTrackFromLibrary(tracks: List<LocalMusicTrack>, startIndex: Int, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        RemMediaControllerHost.playMusic(
            context = getApplication(),
            source = PlaybackSource.AudioPlaylist(
                sourceId = "local_music",
                title = ListeningPlaybackActions.resolvePlaylistTitle(tracks),
                tracks = tracks,
                startIndex = startIndex.coerceIn(0, tracks.lastIndex),
                shuffleEnabled = shuffle
            )
        )
        _uiState.update { it.copy(showMusicPickerSheet = false, showListeningPlayer = true) }
    }

    fun playPickedAudioUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val tracks = LocalMusicRepository.tracksFromPickedUris(getApplication(), uris)
            if (tracks.isEmpty()) {
                showBannerMessage("File audio tidak dapat dibaca")
                return@launch
            }
            playTrackFromLibrary(tracks = tracks, startIndex = 0, shuffle = false)
        }
    }

    fun playLocalMusicByQuery(rawQuery: String) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            when (val res = ListeningPlaybackActions.resolveAndPlayMusicByQuery(app, rawQuery)) {
                MusicQueryResolution.NoLinkedFolder -> {
                    pendingMusicQueryAfterPermission = rawQuery
                    showBannerMessage("Pilih folder musik dulu agar Rem bisa memutar lagu")
                    openMusicPickerSheet()
                }
                is MusicQueryResolution.EmptyLibrary -> {
                    showBannerMessage("Belum ada file musik (MP3/FLAC/M4A/WAV/OGG) di folder \"${res.folderLabel}\".")
                    _uiState.update {
                        it.copy(
                            showMusicPickerSheet = true,
                            musicLibraryTracks = emptyList(),
                            musicLibraryFolders = emptyList(),
                            musicPickerNeedsPermission = !LocalMusicRepository.hasLinkedMusicFolder(app),
                            linkedMusicFolderName = LocalMusicRepository.getLinkedMusicFolderLabel(app),
                            isLoadingMusicLibrary = false
                        )
                    }
                }
                is MusicQueryResolution.NotFound -> {
                    showBannerMessage("Lagu \"${res.query}\" belum ketemu di folder \"${res.folderLabel}\"")
                    _uiState.update {
                        it.copy(
                            showMusicPickerSheet = true,
                            musicLibraryTracks = res.snapshot.tracks,
                            musicLibraryFolders = res.snapshot.folders,
                            musicPickerNeedsPermission = false,
                            linkedMusicFolderName = res.folderLabel,
                            isLoadingMusicLibrary = false
                        )
                    }
                }
                is MusicQueryResolution.Played -> {
                    _uiState.update { it.copy(showMusicPickerSheet = false, showListeningPlayer = true) }
                }
            }
        }
    }

    private fun handlePlayMusicCommand(text: String, isFromInput: Boolean) {
        if (isFromInput) {
            _inputText.value = ""
        }
        val query = ListeningCommandHelper.extractPlayMusicQuery(text)
        if (query.isNotBlank()) {
            playLocalMusicByQuery(query)
        } else {
            openMusicPickerSheet()
        }
    }

    fun deleteListeningDocument(storageFilename: String) {
        if (storageFilename.isBlank()) return
        val displayName = ChatAttachmentStorage.displayNameForAttachment(storageFilename)
        RemMediaControllerHost.clearIfMatching(storageFilename)
        bookBookmarkStore.remove(storageFilename)
        _uiState.update { state ->
            state.copy(
                showListeningPlayer = false,
                pendingAttachments = state.pendingAttachments.filterNot { it == storageFilename }
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            ChatAttachmentStorage.deleteFiles(getApplication(), listOf(storageFilename))
        }
        showBannerMessage("Dokumen \"$displayName\" dihapus")
    }

    fun startListeningBook(filename: String) {
        if (filename.isBlank() || !ChatAttachmentStorage.isDocumentAttachment(filename)) return
        viewModelScope.launch {
            when (
                ListeningPlaybackActions.resolveAndPlayDocument(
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
                    _uiState.update { it.copy(showListeningPlayer = true) }
                }
            }
        }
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
                persistUserMessageWithoutLlm(text.ifBlank { ListeningCommandHelper.COMMAND_LISTENING_BOOK }, attachments)
                startListeningBook(pendingDoc)
            }
            return
        }

        val sessionAttachmentsReversed = _uiState.value.messages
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

    private suspend fun persistUserMessageWithoutLlm(text: String, attachments: List<String>) {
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
            _temporaryMessages.value = _temporaryMessages.value + userMsg
            return
        }
        var sid = _activeSessionId.value
        if (sid <= 0L || chatDao.getSessionById(sid) == null) {
            sid = createSessionWithGreeting()
            lastRegularSessionId = sid
            asistenPrefs.edit().putLong("asisten_current_session_id", sid).apply()
            _activeSessionId.value = sid
            _uiState.update { it.copy(currentSessionId = sid) }
        }
        chatDao.insert(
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
        val curExpr = _uiState.value.currentExpression
        if (curExpr == "thinking" || curExpr == "puzzle") {
            applyExpression("none", autoRevert = false)
        }
    }

    fun undoActionReceipt(messageId: Long, receipt: ChatActionReceiptItem) {
        viewModelScope.launch {
            val res = actionDispatcher.undoActionReceipt(receipt)
            res.onSuccess { summary ->
                val msg = chatDao.getMessageById(messageId)
                val updatedJson = com.ecosystemku.assistant.data.local.ChatContextTraceCodec.markActionUndone(
                    rawJson = msg?.contextTraceJson,
                    receiptId = receipt.id
                )
                if (updatedJson != null) {
                    chatDao.updateContextTraceJson(messageId, updatedJson)
                }
                showBannerMessage("Dibatalkan: $summary")
            }.onFailure { err ->
                showBannerMessage(err.message?.ifBlank { "Gagal membatalkan aksi" } ?: "Gagal membatalkan aksi")
            }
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
        if (!isCallMode && ListeningCommandHelper.isListeningBookCommand(text)) {
            handleListeningBookCommand(text = text, attachments = attachments, isFromInput = isFromInput)
            return
        }
        if (!isCallMode && ListeningCommandHelper.isPlayMusicCommand(text)) {
            handlePlayMusicCommand(text = text, isFromInput = isFromInput)
            return
        }
        if (!isCallMode && ListeningCommandHelper.isQuickActionMentionCommand(text)) {
            viewModelScope.launch {
                val res = QuickMentionCommandExecutor.execute(
                    text = text,
                    db = db,
                    ambientController = ambientController,
                    subAppSnapshotLoader = subAppSnapshotLoader,
                    cuciPrefs = cuciPrefs,
                    isTemporaryReadOnly = _uiState.value.isTemporaryChat,
                    onLastCuciAccSaved = ::refreshCuciPrefsIntoState
                ) ?: return@launch
                if (res.ok && isFromInput) {
                    _inputText.value = ""
                }
                showBannerMessage(res.bannerMessage)
            }
            return
        }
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

    private fun syncAmbientMood(fromExpr: String? = null, resetToNeutral: Boolean = false) {
        val nowMs = System.currentTimeMillis()
        if (resetToNeutral) {
            lastChatExpression = null
            lastChatExpressionAtMs = 0L
        } else if (fromExpr != null && fromExpr != "none") {
            val mapped = RemEmotionalState.mapExpressionToAmbientMood(fromExpr)
            if (mapped != AmbientMood.NEUTRAL) {
                lastChatExpression = fromExpr
                lastChatExpressionAtMs = nowMs
            }
        }
        val ageMs = if (lastChatExpressionAtMs > 0L) nowMs - lastChatExpressionAtMs else Long.MAX_VALUE
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val nextMood = RemEmotionalState.resolveAmbientMood(
            expression = lastChatExpression,
            ageMs = ageMs,
            hourOfDay = hour
        )
        if (nextMood != currentAmbientMood || resetToNeutral) {
            currentAmbientMood = nextMood
            stageController.setAmbientMood(nextMood.key)
        }
    }

    private suspend fun restoreSessionAmbientMood(sessionId: Long) {
        if (sessionId <= 0L) {
            syncAmbientMood(resetToNeutral = true)
            return
        }
        val lastAssistant = chatDao.getLatestBySessionAndRole(sessionId, "assistant")
        if (lastAssistant != null) {
            lastChatExpression = lastAssistant.expressionTag
            lastChatExpressionAtMs = lastAssistant.createdAt
        } else {
            lastChatExpression = null
            lastChatExpressionAtMs = 0L
        }
        syncAmbientMood()
    }

    private fun applyExpression(name: String, autoRevert: Boolean, updateAmbientMood: Boolean = true) {
        exprRevertJob?.cancel()
        if (updateAmbientMood && name != "none") {
            syncAmbientMood(fromExpr = name)
        } else if (name == "none") {
            syncAmbientMood()
        }
        _uiState.update { it.copy(currentExpression = name) }
        if (!_uiState.value.isCallModeActive) {
            stageController.setExpression(name)
        }
        if (autoRevert && name != "none") {
            exprRevertJob = viewModelScope.launch {
                delay(9_000)
                if (_uiState.value.currentExpression == name) {
                    applyExpression("none", autoRevert = false, updateAmbientMood = false)
                }
            }
        }
    }


    private fun showIdleBubble(
        line: BubbleLine,
        durationMs: Long = 3_500L,
        isAutoIdle: Boolean = false
    ) {
        if (!isForeground || !isAsistenTabActive || _uiState.value.isCallModeActive || _uiState.value.isStageHidden) return
        if (_uiState.value.isThinking || _uiState.value.isSpeaking) return
        if (
            AsistenSessionModeHelpers.shouldPlayStageBubbleClip(
                isAutoIdle = isAutoIdle,
                isChatOpen = _uiState.value.isChatOpen,
                hasInputText = _inputText.value.isNotBlank()
            )
        ) {
            audioManager.playBundledAssetClip(line.audio)
        }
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
            syncAmbientMood()
            showIdleBubble(pickStageBubbleLine(idleLines), 5_000L, isAutoIdle = true)
            val startHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            if (startHour >= 22 || startHour < 5) {
                applyExpression("sleepy", autoRevert = true, updateAmbientMood = false)
            } else {
                stageController.playMotion("idle")
            }
            while (isForeground && isAsistenTabActive && !_uiState.value.isCallModeActive && !_uiState.value.isStageHidden) {
                delay((25_000L..40_000L).random())
                if (!isForeground || !isAsistenTabActive || _uiState.value.isCallModeActive || _uiState.value.isStageHidden) break
                syncAmbientMood()
                showIdleBubble(pickStageBubbleLine(idleLines), 5_000L, isAutoIdle = true)
                val loopHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                if ((loopHour >= 22 || loopHour < 5) && (0..1).random() == 0) {
                    applyExpression("sleepy", autoRevert = true, updateAmbientMood = false)
                } else {
                    stageController.playMotion("idle")
                }
            }
        }
    }

    // ── Live2DStageCallbacks ──────────────────────────────────────────────
    override fun onModelReady() {
        _uiState.update { it.copy(isModelReady = true, modelError = null) }
        val pendingTarget = pendingDescribeCostumeId
        if (pendingTarget != null && pendingTarget == _uiState.value.remCostume) {
            val isAuto = pendingDescribeIsAuto
            pendingDescribeCostumeId = null
            pendingDescribeIsAuto = false
            runCostumeVisionDescription(pendingTarget, isAuto = isAuto, waitRenderMs = 350L)
        }
        viewModelScope.launch {
            restoreSessionAmbientMood(_activeSessionId.value)
            delay(450)
            val greetMotion = if ((0..1).random() == 0) "wave" else "bow"
            stageController.playMotion(greetMotion)
            delay(4_900)
            if (_uiState.value.currentExpression == "none") {
                stageController.playMotion("idle")
            }
        }
    }

    override fun onCostumeSnapshot(requestId: String, costumeId: String, dataUrl: String) {
        costumeSnapshotWaiters.remove(requestId)?.complete(costumeId to dataUrl)
    }

    override fun onZoneTapped(zone: String) {
        val now = System.currentTimeMillis()
        if (now - lastBubbleAt < 1_800L) return
        lastBubbleAt = now
        resetIdleTimer()

        when (zone) {
            "head" -> {
                showIdleBubble(pickStageBubbleLine(headLines), 3_500L)
                val expr = if ((0..1).random() == 0) "shame" else "nervous"
                applyExpression(expr, autoRevert = true, updateAmbientMood = false)
            }
            "body" -> {
                showIdleBubble(pickStageBubbleLine(bodyLines), 3_000L)
                stageController.triggerNudge()
                applyExpression("surprise", autoRevert = true, updateAmbientMood = false)
            }
            "leg" -> {
                showIdleBubble(pickStageBubbleLine(legLines), 3_000L)
                applyExpression("appeal", autoRevert = true, updateAmbientMood = false)
            }
        }
    }

    override fun onPetTriggered() {
        resetIdleTimer()
        showIdleBubble(pickStageBubbleLine(petLines), 3_000L)
        applyExpression("happy", autoRevert = true, updateAmbientMood = false)
    }

    override fun onModelError(message: String) {
        if (message.startsWith("costume_load_failed:")) {
            val failedId = message.removePrefix("costume_load_failed:").substringBefore(':')
            if (failedId.isNotEmpty() && failedId != _uiState.value.remCostume) {
                return
            }
            if (pendingDescribeCostumeId == failedId) {
                pendingDescribeCostumeId = null
                pendingDescribeIsAuto = false
            }
            val failedName = _uiState.value.availableCostumes
                .firstOrNull { it.id == failedId }
                ?.displayName
                ?: failedId
            val schedule = loadStageSchedule()
            val occurrence = currentCycleOccurrence(schedule)
            val editor = asistenPrefs.edit()
            val manualPref = asistenPrefs.getString(
                CostumePrefsKeys.PREF_ACTIVE_COSTUME,
                CostumePrefsKeys.COSTUME_MAID_ID
            )
            if (manualPref == failedId) {
                editor.putString(CostumePrefsKeys.PREF_ACTIVE_COSTUME, CostumePrefsKeys.COSTUME_MAID_ID)
            }
            if (schedule.costumeScheduleEnabled && occurrence.slot.costumeId == failedId) {
                editor.putString(StageSchedulePrefsKeys.PREF_COSTUME_LAST_KEY, occurrence.cycleKey)
                pendingScheduledCostumeSlotKey = null
            }
            editor.apply()
            _uiState.update {
                it.copy(
                    remCostume = CostumePrefsKeys.COSTUME_MAID_ID,
                    isModelReady = false,
                    modelError = null
                )
            }
            stageController.setCostume(CostumePrefsKeys.COSTUME_MAID_ID, null)
            showBannerMessage("Kostum \"$failedName\" gagal dimuat, kembali ke Maid")
            return
        }
        _uiState.update { it.copy(isModelReady = false, modelError = message) }
    }

    override fun onCleared() {
        super.onCleared()
        pendingDescribeCostumeId = null
        pendingDescribeIsAuto = false
        describeCostumeJob?.cancel()
        describeCostumeJob = null
        costumeSnapshotWaiters.values.forEach { it.cancel() }
        costumeSnapshotWaiters.clear()
        RemCallServiceHost.onEndCallRequested = null
        RemCallServiceHost.stop(getApplication())
        ambientController.setSpeaking(false)
        ambientController.setCallModeActive(false)
        audioManager.release()
    }

    companion object {
        private const val MANUAL_COSTUME_RESTORE_KEY = "__manual_restore__"
    }
}
