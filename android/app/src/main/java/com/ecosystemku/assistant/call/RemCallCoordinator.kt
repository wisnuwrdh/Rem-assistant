package com.ecosystemku.assistant.call

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicLong
import com.ecosystemku.assistant.data.audio.BluetoothCallAudioMode
import com.ecosystemku.assistant.data.audio.CallAudioPhase
import com.ecosystemku.assistant.data.audio.CallAudioRoute
import com.ecosystemku.assistant.data.audio.CallAudioRouter
import com.ecosystemku.assistant.data.audio.TtsAudioManager
import com.ecosystemku.assistant.data.audio.TtsEngineMode
import com.ecosystemku.assistant.data.kg.BehavioralSignalSync
import com.ecosystemku.assistant.data.kg.KnowledgeGraphRepository
import com.ecosystemku.assistant.data.local.ApiKeyStore
import com.ecosystemku.assistant.data.local.AssistantDatabase
import com.ecosystemku.assistant.data.local.ChatAttachmentStorage
import com.ecosystemku.assistant.data.local.ChatAttachmentsCodec
import com.ecosystemku.assistant.data.local.ChatMessageEntity
import com.ecosystemku.assistant.data.local.ContentProfileEntity
import com.ecosystemku.assistant.data.local.SkillJsonListCodec
import com.ecosystemku.assistant.data.network.ChatSseClient
import com.ecosystemku.assistant.data.network.LinkkuMetaClient
import com.ecosystemku.assistant.data.network.MaxTokensPreset
import com.ecosystemku.assistant.data.network.MemoryClient
import com.ecosystemku.assistant.data.network.MemoryProfileData
import com.ecosystemku.assistant.data.network.ToolCallMode
import com.ecosystemku.assistant.data.skills.RemSkillRegistry
import com.ecosystemku.assistant.data.skills.SkillReferenceRetriever
import com.ecosystemku.assistant.data.skills.SkillFileStore
import com.ecosystemku.assistant.device.AndroidDeviceBridge
import com.ecosystemku.assistant.device.DeviceActionEvent
import com.ecosystemku.assistant.domain.asisten.LocalArchiveSearchEngine
import com.ecosystemku.assistant.domain.asisten.OrchestratorSnapshot
import com.ecosystemku.assistant.domain.asisten.OrchestratorUiCallbacks
import com.ecosystemku.assistant.domain.asisten.RemActionDispatcher
import com.ecosystemku.assistant.domain.asisten.RemChatOrchestrator
import com.ecosystemku.assistant.domain.asisten.RemPromptBuilder
import com.ecosystemku.assistant.domain.asisten.RemSessionStore
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuUiState
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuUiState
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuUiState
import com.ecosystemku.assistant.ui.asisten.VoiceTranscriptHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Snapshot state panggilan Rem yang dapat disinkronkan oleh UI ([RemCallScreen]),
 * [AsistenViewModel], dan notifikasi persisten [RemCallForegroundService].
 */
data class RemCallSessionState(
    val isCallActive: Boolean = false,
    val isMicMuted: Boolean = false,
    val isThinking: Boolean = false,
    val isSpeaking: Boolean = false,
    val isCallAudioBusy: Boolean = false,
    val isRecognizerListening: Boolean = false,
    val micRms: Float = 0f,
    val liveTranscript: String = "",
    val speechError: String? = null,
    val streamingText: String = "",
    val thinkingStatus: String = "",
    val callAudioRoute: CallAudioRoute = CallAudioRoute.SPEAKER,
    val bluetoothAudioMode: BluetoothCallAudioMode = BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC,
    val isBluetoothScoActive: Boolean = false,
    val callEngineLabel: String = "Klip Bawaan",
    val elapsedSeconds: Int = 0,
    val callStartedAtMs: Long = 0L,
    val activeSessionId: Long = 0L,
    val isTemporaryChat: Boolean = false,
    val lastAssistantMessage: String = "",
    val profileName: String = "Mahfud",
    val isTtsMuted: Boolean = false
)

/**
 * Jembatan opsional saat panggilan dimulai dari mode Obrolan Temporary di [AsistenViewModel].
 */
interface TemporaryCallDelegate {
    fun getSnapshot(): OrchestratorSnapshot
    fun getHistoryMessages(): List<ChatMessageEntity>
    fun appendUserMessage(message: ChatMessageEntity)
    fun appendAssistantMessage(message: ChatMessageEntity)
    fun updateActiveSkills(skillIds: List<String>)
}

/**
 * Pengelola sesi Mode Telepon Rem tingkat-aplikasi yang terpisah dari lifecycle UI.
 * Mengelola loop [SpeechRecognizer], transisi Bluetooth SCO↔A2DP, dan pemanggilan
 * [RemChatOrchestrator] agar panggilan tetap berjalan saat layar mati melalui [RemCallForegroundService].
 */
object RemCallCoordinator {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var sseClient: ChatSseClient? = null

    @Volatile
    private var sharedAudioManager: TtsAudioManager? = null

    @Volatile
    private var callOrchestrator: RemChatOrchestrator? = null

    @Volatile
    private var observersStarted = false

    @Volatile
    private var temporaryDelegate: TemporaryCallDelegate? = null

    @Volatile
    private var liveSnapshotProvider: (() -> OrchestratorSnapshot)? = null

    @Volatile
    private var onChatTtsError: ((String) -> Unit)? = null

    @Volatile
    private var cachedSnapshot: OrchestratorSnapshot = OrchestratorSnapshot(
        profileName = "Mahfud",
        memoryProfile = MemoryProfileData(),
        isMuted = false,
        autoLearnMemory = true,
        kgMicroQuestionsEnabled = true,
        skillsEnabled = true,
        currentExpression = "none",
        totalKronikCount = 0,
        cuciMoneyState = CuciMoneyUiState(),
        linkkuState = LinkkuUiState(),
        idekuState = IdekuUiState(),
        dailyOsState = DailyOsUiState(),
        kontenKuState = KontenKuUiState(),
        deviceLocationOptIn = false,
        toolCallMode = ToolCallMode.AUTO,
        maxTokens = MaxTokensPreset.NORMAL.tokens
    )

    private val _state = MutableStateFlow(RemCallSessionState())
    val state: StateFlow<RemCallSessionState> = _state.asStateFlow()

    private val _bannerMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val bannerMessages: SharedFlow<String> = _bannerMessages.asSharedFlow()

    private val _errorMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val errorMessages: SharedFlow<String> = _errorMessages.asSharedFlow()

    private val _deviceEvents = MutableSharedFlow<DeviceActionEvent>(extraBufferCapacity = 8)
    val deviceEvents: SharedFlow<DeviceActionEvent> = _deviceEvents.asSharedFlow()

    private val _listenRetryEpoch = MutableStateFlow(0)
    private val _recognizerEpoch = MutableStateFlow(0)

    private var recognizer: SpeechRecognizer? = null
    private var listenJob: Job? = null
    private var retryDelayJob: Job? = null
    private var durationJob: Job? = null
    private var callTurnJob: Job? = null
    private var pendingConnectChime: Boolean = false
    private var hasDeliveredSessionResult: Boolean = false
    private var lastSentTranscript: String = ""
    private var lastSentAtMs: Long = 0L
    private var consecutiveBusyErrors: Int = 0
    private var consecutiveAudioErrors: Int = 0
    private val nextTempCallMsgId = AtomicLong(-1_000_000L)

    fun isCallActive(): Boolean = _state.value.isCallActive

    fun getSseClient(): ChatSseClient {
        val existing = sseClient
        if (existing != null) return existing
        return synchronized(this) {
            sseClient ?: ChatSseClient().also { sseClient = it }
        }
    }

    fun getAudioManager(context: Context): TtsAudioManager {
        val app = context.applicationContext
        appContext = app
        ApiKeyStore.init(app)
        val existing = sharedAudioManager
        if (existing != null) {
            ensureAudioObservers(existing)
            return existing
        }
        return synchronized(this) {
            sharedAudioManager ?: TtsAudioManager(app, getSseClient().httpClient).also { manager ->
                sharedAudioManager = manager
                ensureAudioObservers(manager)
            }
        }
    }

    fun setChatTtsErrorListener(listener: ((String) -> Unit)?) {
        onChatTtsError = listener
    }

    fun attachUiSnapshotProvider(provider: (() -> OrchestratorSnapshot)?) {
        liveSnapshotProvider = provider
    }

    fun setBluetoothAudioMode(context: Context, mode: BluetoothCallAudioMode) {
        val audio = getAudioManager(context)
        audio.setBluetoothAudioMode(mode)
        _state.update { it.copy(bluetoothAudioMode = mode) }
    }

    fun startCallFromUi(
        context: Context,
        sessionId: Long,
        temporaryCallDelegate: TemporaryCallDelegate? = null,
        initialLastAssistant: String = ""
    ): Boolean {
        val app = context.applicationContext
        val am = getAudioManager(app)
        if (!ApiKeyStore.isLlmConfigured(app)) {
            _errorMessages.tryEmit("LLM belum diatur. Isi Base URL, Model, & API Key di Setelan.")
            return false
        }
        val micGranted = ContextCompat.checkSelfPermission(
            app,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!micGranted) {
            _bannerMessages.tryEmit("Izin mikrofon diperlukan untuk Mode Telepon")
            return false
        }
        if (_state.value.isCallActive) return true

        temporaryDelegate = temporaryCallDelegate
        beginCallSession(
            app = app,
            audioManager = am,
            sessionIdOverride = sessionId,
            playConnectTone = false,
            fromService = false,
            initialLastAssistant = initialLastAssistant
        )
        RemCallForegroundService.startServiceForCall(app)
        return true
    }

    internal fun ensureCallStartedFromService(
        context: Context,
        sessionIdOverride: Long = 0L,
        playConnectTone: Boolean = false
    ): Boolean {
        val app = context.applicationContext
        val am = getAudioManager(app)
        if (!ApiKeyStore.isLlmConfigured(app)) {
            _errorMessages.tryEmit("LLM belum diatur. Isi Base URL, Model, & API Key di Setelan.")
            return false
        }
        val micGranted = ContextCompat.checkSelfPermission(
            app,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!micGranted) {
            _bannerMessages.tryEmit("Izin mikrofon diperlukan untuk Mode Telepon")
            return false
        }
        if (_state.value.isCallActive) {
            return true
        }
        temporaryDelegate = null
        beginCallSession(
            app = app,
            audioManager = am,
            sessionIdOverride = sessionIdOverride,
            playConnectTone = playConnectTone,
            fromService = true,
            initialLastAssistant = ""
        )
        return true
    }

    fun toggleMicMute() {
        if (!_state.value.isCallActive) return
        val nextMuted = !_state.value.isMicMuted
        _state.update {
            it.copy(
                isMicMuted = nextMuted,
                isRecognizerListening = if (nextMuted) false else it.isRecognizerListening,
                micRms = if (nextMuted) 0f else it.micRms,
                liveTranscript = if (nextMuted) "" else it.liveTranscript
            )
        }
    }

    fun toggleSpeaker() {
        if (!_state.value.isCallActive) return
        sharedAudioManager?.toggleCallOutputRoute()
    }

    fun bargeIn() {
        if (!_state.value.isCallActive) return
        cancelActiveTurn()
        _state.update {
            it.copy(
                isMicMuted = false,
                isThinking = false,
                thinkingStatus = "",
                isCallAudioBusy = false,
                speechError = null
            )
        }
        _listenRetryEpoch.update { it + 1 }
    }

    fun endCall(fromService: Boolean = false) {
        if (!_state.value.isCallActive) {
            if (!fromService) {
                appContext?.let { RemCallForegroundService.stopServiceAfterCall(it) }
            }
            return
        }
        cancelActiveTurn()
        listenJob?.cancel()
        listenJob = null
        retryDelayJob?.cancel()
        retryDelayJob = null
        durationJob?.cancel()
        durationJob = null
        pendingConnectChime = false
        temporaryDelegate = null
        lastSentTranscript = ""
        lastSentAtMs = 0L
        consecutiveBusyErrors = 0
        consecutiveAudioErrors = 0

        destroySpeechRecognizerOnMain()
        sharedAudioManager?.exitCallMode()

        _state.value = RemCallSessionState(
            bluetoothAudioMode = _state.value.bluetoothAudioMode
        )

        if (!fromService) {
            appContext?.let { RemCallForegroundService.stopServiceAfterCall(it) }
        }
    }

    private fun beginCallSession(
        app: Context,
        audioManager: TtsAudioManager,
        sessionIdOverride: Long,
        playConnectTone: Boolean,
        fromService: Boolean,
        initialLastAssistant: String
    ) {
        val prefs = app.getSharedPreferences("asisten_prefs", Context.MODE_PRIVATE)
        val profileName = prefs.getString("asisten_profile_name", "Mahfud")
            ?.trim()
            ?.ifBlank { "Mahfud" }
            ?: "Mahfud"
        val isMuted = prefs.getBoolean("asisten_muted", false)
        val clipMuted = prefs.getBoolean("asisten_voice_clip_muted", false)
        val ttsMode = TtsEngineMode.fromKey(
            prefs.getString("asisten_tts_engine_mode", TtsEngineMode.AUTO.key)
        )
        val btMode = BluetoothCallAudioMode.fromKey(
            prefs.getString(BluetoothCallAudioMode.PREF_KEY, BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC.key)
        )

        audioManager.setTtsMuted(isMuted)
        audioManager.setClipMuted(clipMuted)
        audioManager.setEngineMode(ttsMode)
        audioManager.setBluetoothAudioMode(btMode)
        audioManager.prewarmLocalPiperIfReady()
        audioManager.enterCallMode(
            preferSpeakerWhenNoExternal = true,
            bluetoothMode = btMode,
            initialPhase = CallAudioPhase.LISTENING
        )

        val nowMs = System.currentTimeMillis()
        pendingConnectChime = playConnectTone
        consecutiveBusyErrors = 0
        consecutiveAudioErrors = 0
        lastSentTranscript = ""
        lastSentAtMs = 0L

        _state.value = RemCallSessionState(
            isCallActive = true,
            isMicMuted = false,
            isThinking = false,
            isSpeaking = false,
            isCallAudioBusy = false,
            isRecognizerListening = false,
            micRms = 0f,
            liveTranscript = "",
            speechError = if (SpeechRecognizer.isRecognitionAvailable(app)) {
                null
            } else {
                "Pengenal suara tidak tersedia di perangkat ini."
            },
            streamingText = "",
            thinkingStatus = "",
            callAudioRoute = audioManager.callAudioRoute.value,
            bluetoothAudioMode = btMode,
            isBluetoothScoActive = audioManager.isBluetoothScoActive.value,
            callEngineLabel = audioManager.getCallEngineLabel(),
            elapsedSeconds = 0,
            callStartedAtMs = nowMs,
            activeSessionId = sessionIdOverride,
            isTemporaryChat = temporaryDelegate != null,
            lastAssistantMessage = initialLastAssistant,
            profileName = profileName,
            isTtsMuted = isMuted
        )

        if (isMuted) {
            _bannerMessages.tryEmit("Suara TTS Rem sedang dibisukan — nyalakan ikon speaker di chat agar Rem bersuara")
        }

        scope.launch {
            refreshSnapshotFromStore(app)
            if (temporaryDelegate == null && _state.value.isCallActive && _state.value.activeSessionId <= 0L) {
                val db = AssistantDatabase.getInstance(app)
                val resolved = RemSessionStore.resolveOrCreateActiveSessionId(
                    asistenPrefs = prefs,
                    chatDao = db.chatDao(),
                    profileName = profileName
                )
                val lastAssistant = db.chatDao().getRecentBySessionDesc(resolved, 20)
                    .firstOrNull { it.role == "assistant" }
                    ?.content
                    .orEmpty()
                _state.update {
                    if (it.isCallActive) {
                        it.copy(
                            activeSessionId = resolved,
                            lastAssistantMessage = it.lastAssistantMessage.ifBlank { lastAssistant }
                        )
                    } else it
                }
            }
        }

        startDurationTimer()
        ensureSpeechRecognizerOnMain(app)
        _listenRetryEpoch.update { it + 1 }
    }

    private fun ensureAudioObservers(audioManager: TtsAudioManager) {
        if (observersStarted) return
        observersStarted = true

        audioManager.onTtsError = { rawMsg ->
            val formatted = TtsAudioManager.formatErrorBanner(rawMsg)
            if (_state.value.isCallActive) {
                _bannerMessages.tryEmit(formatted)
            }
            onChatTtsError?.invoke(rawMsg)
        }

        scope.launch {
            audioManager.isSpeaking.collect { speaking ->
                if (_state.value.isCallActive) {
                    _state.update { it.copy(isSpeaking = speaking) }
                }
            }
        }
        scope.launch {
            audioManager.isCallAudioBusy.collect { busy ->
                if (_state.value.isCallActive) {
                    _state.update { it.copy(isCallAudioBusy = busy) }
                }
            }
        }
        scope.launch {
            audioManager.callAudioRoute.collect { route ->
                if (_state.value.isCallActive) {
                    _state.update { it.copy(callAudioRoute = route) }
                }
            }
        }
        scope.launch {
            audioManager.bluetoothAudioMode.collect { mode ->
                _state.update { it.copy(bluetoothAudioMode = mode) }
            }
        }
        scope.launch {
            audioManager.isBluetoothScoActive.collect { sco ->
                _state.update { it.copy(isBluetoothScoActive = sco) }
            }
        }

        // Loop evaluator SpeechRecognizer yang sepenuhnya terlepas dari lifecycle UI.
        scope.launch {
            combine(
                _state.map { computeShouldListen(it) },
                _listenRetryEpoch,
                _recognizerEpoch
            ) { shouldListen, retryEpoch, recEpoch ->
                Triple(shouldListen, retryEpoch, recEpoch)
            }.distinctUntilChanged().collect { (shouldListen, _, _) ->
                handleListenConditionChanged(shouldListen)
            }
        }
    }

    private fun computeShouldListen(st: RemCallSessionState): Boolean {
        val ctx = appContext ?: return false
        val speechAvail = SpeechRecognizer.isRecognitionAvailable(ctx)
        return st.isCallActive &&
            speechAvail &&
            !st.isMicMuted &&
            !st.isThinking &&
            !st.isSpeaking &&
            !st.isCallAudioBusy
    }

    private fun handleListenConditionChanged(shouldListen: Boolean) {
        val app = appContext ?: return
        val audio = sharedAudioManager ?: return

        if (!shouldListen) {
            listenJob?.cancel()
            listenJob = null
            retryDelayJob?.cancel()
            retryDelayJob = null
            _state.update {
                it.copy(
                    isRecognizerListening = false,
                    micRms = 0f,
                    liveTranscript = ""
                )
            }
            runCatching { recognizer?.cancel() }

            val st = _state.value
            if (st.isCallActive && !st.isMicMuted && (st.isThinking || st.isSpeaking || st.isCallAudioBusy)) {
                audio.setCallAudioPhase(CallAudioPhase.SPEAKING)
            }
            return
        }

        listenJob?.cancel()
        listenJob = scope.launch {
            val stBefore = _state.value
            if (!stBefore.isCallActive) return@launch
            val transitionedToSco = audio.setCallAudioPhase(CallAudioPhase.LISTENING)
            val btMode = stBefore.bluetoothAudioMode

            if (pendingConnectChime) {
                pendingConnectChime = false
                val connectDelayMs = if (btMode != BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC &&
                    audio.isBluetoothMicAvailable()
                ) {
                    CallAudioRouter.HYBRID_TRANSITION_DELAY_MS
                } else {
                    260L
                }
                delay(connectDelayMs)
                if (!isActive || !computeShouldListen(_state.value)) return@launch
                audio.playCallCueTone(isConnectChime = true)
                delay(110L)
            } else if (btMode == BluetoothCallAudioMode.HYBRID_AUTO_SWITCH && transitionedToSco) {
                delay(CallAudioRouter.HYBRID_TRANSITION_DELAY_MS)
                if (!isActive || !computeShouldListen(_state.value)) return@launch
                audio.playCallCueTone(isConnectChime = false)
                delay(110L)
            } else {
                val echoGuardMs = if (stBefore.callAudioRoute == CallAudioRoute.SPEAKER) 450L else 280L
                delay(echoGuardMs)
            }

            if (!isActive || !computeShouldListen(_state.value)) return@launch
            val activeSr = ensureSpeechRecognizerOnMain(app)
            if (activeSr == null) {
                _state.update {
                    it.copy(
                        isRecognizerListening = false,
                        speechError = "Gagal menginisialisasi pengenal suara."
                    )
                }
                return@launch
            }
            hasDeliveredSessionResult = false
            _state.update { it.copy(speechError = null) }
            runCatching {
                activeSr.startListening(buildCallSpeechIntent(app))
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isRecognizerListening = false,
                        speechError = err.message ?: "Gagal menyalakan mikrofon."
                    )
                }
            }
        }
    }

    private fun ensureSpeechRecognizerOnMain(app: Context): SpeechRecognizer? {
        if (!SpeechRecognizer.isRecognitionAvailable(app)) return null
        val existing = recognizer
        if (existing != null) return existing

        val sr = runCatching { SpeechRecognizer.createSpeechRecognizer(app) }.getOrNull()
        recognizer = sr
        if (sr == null) {
            _state.update { it.copy(speechError = "Gagal menginisialisasi pengenal suara.") }
            return null
        }

        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (recognizer !== sr || !_state.value.isCallActive) return
                hasDeliveredSessionResult = false
                consecutiveBusyErrors = 0
                consecutiveAudioErrors = 0
                _state.update {
                    it.copy(
                        isRecognizerListening = true,
                        speechError = null
                    )
                }
            }

            override fun onBeginningOfSpeech() {
                if (recognizer !== sr || !_state.value.isCallActive) return
                _state.update { it.copy(isRecognizerListening = true) }
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (recognizer !== sr || !_state.value.isCallActive) return
                val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _state.update { it.copy(micRms = norm) }
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                if (recognizer !== sr || !_state.value.isCallActive) return
                _state.update { it.copy(isRecognizerListening = false, micRms = 0f) }
            }

            override fun onError(error: Int) {
                if (recognizer !== sr || !_state.value.isCallActive) return
                _state.update { it.copy(isRecognizerListening = false, micRms = 0f) }
                if (!computeShouldListen(_state.value)) return

                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        _state.update { it.copy(liveTranscript = "") }
                        _listenRetryEpoch.update { it + 1 }
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                    SpeechRecognizer.ERROR_CLIENT -> {
                        runCatching { sr.cancel() }
                        consecutiveBusyErrors++
                        scheduleRetryAfterDelay(500L) {
                            if (consecutiveBusyErrors >= 3) {
                                consecutiveBusyErrors = 0
                                destroySpeechRecognizerOnMain()
                                ensureSpeechRecognizerOnMain(app)
                                _recognizerEpoch.update { it + 1 }
                            } else {
                                _listenRetryEpoch.update { it + 1 }
                            }
                        }
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        _state.update { it.copy(speechError = "Izin mikrofon diperlukan untuk mode telepon.") }
                    }
                    SpeechRecognizer.ERROR_AUDIO -> {
                        consecutiveAudioErrors++
                        if (consecutiveAudioErrors <= 2) {
                            runCatching { sr.cancel() }
                            scheduleRetryAfterDelay(650L) {
                                _listenRetryEpoch.update { it + 1 }
                            }
                        } else {
                            _state.update { it.copy(speechError = "Gagal merekam audio dari mikrofon.") }
                        }
                    }
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                        _state.update { it.copy(speechError = "Koneksi pengenal suara bermasalah, mencoba ulang...") }
                        scheduleRetryAfterDelay(900L) {
                            _listenRetryEpoch.update { it + 1 }
                        }
                    }
                    else -> {
                        scheduleRetryAfterDelay(500L) {
                            _listenRetryEpoch.update { it + 1 }
                        }
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                if (recognizer !== sr || !_state.value.isCallActive || hasDeliveredSessionResult) return
                hasDeliveredSessionResult = true
                consecutiveBusyErrors = 0
                consecutiveAudioErrors = 0
                _state.update { it.copy(isRecognizerListening = false, micRms = 0f) }

                val matches = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    .orEmpty()
                val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                val spoken = VoiceTranscriptHelper.pickBestCandidate(matches, scores)
                    .ifBlank { VoiceTranscriptHelper.normalizeAppTerms(_state.value.liveTranscript) }
                    .trim()
                _state.update { it.copy(liveTranscript = "") }

                val nowMs = System.currentTimeMillis()
                val isRapidDuplicate = spoken.isNotBlank() &&
                    spoken.equals(lastSentTranscript, ignoreCase = true) &&
                    (nowMs - lastSentAtMs) < 1_500L

                if (spoken.isNotBlank() && !isRapidDuplicate && computeShouldListen(_state.value)) {
                    lastSentTranscript = spoken
                    lastSentAtMs = nowMs
                    sharedAudioManager?.setCallAudioPhase(CallAudioPhase.SPEAKING)
                    sendCallMessage(spoken)
                } else if (computeShouldListen(_state.value)) {
                    _listenRetryEpoch.update { it + 1 }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (recognizer !== sr || !_state.value.isCallActive) return
                val rawPartial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (rawPartial.isNotEmpty()) {
                    _state.update {
                        it.copy(liveTranscript = VoiceTranscriptHelper.normalizeAppTerms(rawPartial))
                    }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        return sr
    }

    private fun scheduleRetryAfterDelay(delayMs: Long, action: () -> Unit) {
        retryDelayJob?.cancel()
        retryDelayJob = scope.launch {
            delay(delayMs)
            if (_state.value.isCallActive && computeShouldListen(_state.value)) {
                action()
            }
        }
    }

    private fun destroySpeechRecognizerOnMain() {
        val sr = recognizer
        recognizer = null
        if (sr != null) {
            runCatching {
                sr.cancel()
                sr.destroy()
            }
        }
    }

    private fun startDurationTimer() {
        durationJob?.cancel()
        durationJob = scope.launch {
            while (isActive && _state.value.isCallActive) {
                delay(1_000L)
                if (_state.value.isCallActive) {
                    _state.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
                }
            }
        }
    }

    private fun cancelActiveTurn() {
        callTurnJob?.cancel()
        callTurnJob = null
        sharedAudioManager?.stop()
        _state.update {
            it.copy(
                isThinking = false,
                thinkingStatus = "",
                streamingText = ""
            )
        }
    }

    fun sendCallMessage(spokenText: String) {
        val app = appContext ?: return
        val text = spokenText.trim()
        val st = _state.value
        if (text.isEmpty() || !st.isCallActive || st.isThinking || st.isSpeaking || st.isCallAudioBusy) return
        if (!ApiKeyStore.isLlmConfigured(app)) {
            _errorMessages.tryEmit("LLM belum diatur. Isi Base URL, Model, & API Key di Setelan.")
            return
        }

        _state.update {
            it.copy(
                isThinking = true,
                thinkingStatus = "Menyusun konteks & keahlian...",
                streamingText = ""
            )
        }

        callTurnJob?.cancel()
        callTurnJob = scope.launch {
            try {
                val orchestrator = getOrCreateOrchestrator(app)
                refreshSnapshotFromStore(app)
                val nowTs = System.currentTimeMillis()
                val tempDel = temporaryDelegate
                if (tempDel != null) {
                    val userMsg = ChatMessageEntity(
                        id = nextTempCallMsgId.getAndDecrement(),
                        sessionId = 0L,
                        role = "user",
                        content = text,
                        createdAt = nowTs
                    )
                    tempDel.appendUserMessage(userMsg)
                    val updatedMsgs = tempDel.getHistoryMessages()
                    val tempDocs = updatedMsgs.flatMap {
                        ChatAttachmentsCodec.decode(it.attachmentsJson)
                            .filter(ChatAttachmentStorage::isDocumentAttachment)
                    }
                    orchestrator.streamReply(
                        sessionId = 0L,
                        sourceUserMsgId = userMsg.id,
                        historyOverride = orchestrator.buildHistoryTurns(updatedMsgs.takeLast(10)),
                        isCallMode = true,
                        isTemporaryChat = true,
                        docFilesOverride = tempDocs
                    )
                } else {
                    val prefs = app.getSharedPreferences("asisten_prefs", Context.MODE_PRIVATE)
                    val db = AssistantDatabase.getInstance(app)
                    val chatDao = db.chatDao()
                    var sid = _state.value.activeSessionId
                    if (sid <= 0L || chatDao.getSessionById(sid) == null) {
                        sid = RemSessionStore.resolveOrCreateActiveSessionId(
                            asistenPrefs = prefs,
                            chatDao = chatDao,
                            profileName = _state.value.profileName
                        )
                        _state.update { it.copy(activeSessionId = sid) }
                    }
                    val userMsgId = chatDao.insert(
                        ChatMessageEntity(
                            sessionId = sid,
                            role = "user",
                            content = text,
                            createdAt = nowTs
                        )
                    )
                    val session = chatDao.getSessionById(sid)
                    if (session != null && session.title == "Obrolan Baru") {
                        val cleanTitle = text.replace('\n', ' ').trim()
                        val autoTitle = if (cleanTitle.length > 42) cleanTitle.take(42) + "..." else cleanTitle.ifBlank { "Obrolan" }
                        chatDao.updateSession(sid, autoTitle, nowTs)
                    } else {
                        chatDao.touchSession(sid, nowTs)
                    }
                    orchestrator.streamReply(
                        sessionId = sid,
                        sourceUserMsgId = userMsgId,
                        isCallMode = true
                    )
                }
            } finally {
                if (callTurnJob == coroutineContext[Job] && _state.value.isThinking) {
                    _state.update {
                        it.copy(
                            isThinking = false,
                            thinkingStatus = ""
                        )
                    }
                }
            }
        }
    }

    private fun getOrCreateOrchestrator(app: Context): RemChatOrchestrator {
        val existing = callOrchestrator
        if (existing != null) return existing

        val db = AssistantDatabase.getInstance(app)
        val asistenPrefs = app.getSharedPreferences("asisten_prefs", Context.MODE_PRIVATE)
        val cuciPrefs = app.getSharedPreferences("cucimoney_prefs", Context.MODE_PRIVATE)
        val client = getSseClient()
        val skillFileStore = SkillFileStore(app)
        val skillDao = db.skillDao()
        val kgDao = db.knowledgeGraphDao()
        val kgRepository = KnowledgeGraphRepository(kgDao)
        val behavioralSignalSync = BehavioralSignalSync(db, kgRepository)
        val skillRegistry = RemSkillRegistry(app, skillDao, skillFileStore)
        val skillReferenceRetriever = SkillReferenceRetriever(skillDao)
        val linkkuMetaClient = LinkkuMetaClient(client.httpClient)

        val promptBuilder = RemPromptBuilder(
            chatDao = db.chatDao(),
            userMemoryDao = db.userMemoryDao(),
            kgRepository = kgRepository,
            kronikDao = db.kronikDao(),
            linkkuDao = db.linkkuDao(),
            remReminderDao = db.remReminderDao(),
            skillRegistry = skillRegistry,
            skillReferenceRetriever = skillReferenceRetriever
        )
        val searchEngine = LocalArchiveSearchEngine(
            appContext = app,
            kronikDao = db.kronikDao(),
            idekuDao = db.idekuDao(),
            chatDao = db.chatDao(),
            userMemoryDao = db.userMemoryDao(),
            remReminderDao = db.remReminderDao(),
            kgRepository = kgRepository,
            linkkuMetaClient = linkkuMetaClient,
            skillReferenceRetriever = skillReferenceRetriever,
            kontenKuDao = db.kontenKuDao()
        )
        val actionDispatcher = RemActionDispatcher(
            appContext = app,
            backgroundScope = scope,
            userMemoryDao = db.userMemoryDao(),
            kgRepository = kgRepository,
            kronikDao = db.kronikDao(),
            linkkuDao = db.linkkuDao(),
            linkkuMetaClient = linkkuMetaClient,
            cuciMoneyDao = db.cuciMoneyDao(),
            idekuDao = db.idekuDao(),
            dailyOsDao = db.dailyOsDao(),
            remReminderDao = db.remReminderDao(),
            wishlistCallbacks = RemSessionStore.createWishlistCallbacks(cuciPrefs, db),
            onDeviceEvent = { event -> handleDeviceEventInCall(app, event) },
            skillRegistry = skillRegistry,
            chatDao = db.chatDao(),
            kontenKuDao = db.kontenKuDao()
        )
        val created = RemChatOrchestrator(
            appContext = app,
            scope = scope,
            asistenPrefs = asistenPrefs,
            chatDao = db.chatDao(),
            userMemoryDao = db.userMemoryDao(),
            kgRepository = kgRepository,
            behavioralSignalSync = behavioralSignalSync,
            sseClient = client,
            memoryClient = MemoryClient(client.httpClient),
            audioManager = getAudioManager(app),
            promptBuilder = promptBuilder,
            searchEngine = searchEngine,
            actionDispatcher = actionDispatcher,
            callbacks = object : OrchestratorUiCallbacks {
                override fun getSnapshot(): OrchestratorSnapshot =
                    temporaryDelegate?.getSnapshot()
                        ?: liveSnapshotProvider?.invoke()
                        ?: cachedSnapshot

                override fun setThinking(thinking: Boolean) {
                    _state.update { it.copy(isThinking = thinking) }
                }

                override fun setThinkingStatus(status: String) {
                    _state.update { it.copy(thinkingStatus = status) }
                }

                override fun setStreamingText(text: String) {
                    _state.update {
                        it.copy(
                            streamingText = text,
                            lastAssistantMessage = if (text.isNotBlank()) text else it.lastAssistantMessage
                        )
                    }
                }

                override fun setErrorMessage(message: String?) {
                    if (!message.isNullOrBlank()) {
                        _errorMessages.tryEmit(message)
                    }
                }

                override fun setPendingOpenApp(app: String?) = Unit

                override fun setLearningMemory(learning: Boolean) = Unit

                override fun applyExpression(name: String, autoRevert: Boolean) = Unit

                override fun showBanner(message: String) {
                    _bannerMessages.tryEmit(message)
                }

                override fun onMemoryMutated(forceRefresh: Boolean) = Unit

                override fun onDevicePermissionNeeded(event: DeviceActionEvent.RequestPermission) {
                    _deviceEvents.tryEmit(event)
                }

                override fun onTemporaryAssistantMessage(message: ChatMessageEntity) {
                    temporaryDelegate?.appendAssistantMessage(message)
                    _state.update { it.copy(lastAssistantMessage = message.content) }
                }

                override fun onTemporaryActiveSkillsChanged(skillIds: List<String>) {
                    temporaryDelegate?.updateActiveSkills(skillIds)
                }

                override fun resetIdleTimer() = Unit

                override fun hideIdleBubble() = Unit
            }
        )
        callOrchestrator = created
        return created
    }

    private fun handleDeviceEventInCall(app: Context, event: DeviceActionEvent) {
        if (event is DeviceActionEvent.RequestPermission) {
            _deviceEvents.tryEmit(event)
            return
        }
        val err = AndroidDeviceBridge.executeAction(app, event)
        if (!err.isNullOrBlank()) {
            _bannerMessages.tryEmit(err)
        }
    }

    private suspend fun refreshSnapshotFromStore(app: Context) {
        if (temporaryDelegate != null || liveSnapshotProvider != null) return
        val db = AssistantDatabase.getInstance(app)
        val asistenPrefs = app.getSharedPreferences("asisten_prefs", Context.MODE_PRIVATE)
        val cuciPrefs = app.getSharedPreferences("cucimoney_prefs", Context.MODE_PRIVATE)
        val profileName = asistenPrefs.getString("asisten_profile_name", "Mahfud")
            ?.trim()?.ifBlank { "Mahfud" } ?: "Mahfud"
        val rawMemProfile = asistenPrefs.getString("asisten_memory_profile_json", null)
        val memProfile = if (!rawMemProfile.isNullOrBlank()) {
            runCatching { DailyOsHelpers.json.decodeFromString<MemoryProfileData>(rawMemProfile) }
                .getOrDefault(MemoryProfileData())
        } else {
            MemoryProfileData()
        }
        val books = db.cuciMoneyDao().getAllBooks()
        val savedBookId = cuciPrefs.getLong("cm_book_id", 1L)
        val activeBookId = if (books.any { it.id == savedBookId }) savedBookId else (books.firstOrNull()?.id ?: 1L)
        val lastAccMap = runCatching {
            CuciMoneyHelpers.json.decodeFromString<Map<Long, Long>>(
                cuciPrefs.getString("cm_last_acc", "{}").orEmpty()
            )
        }.getOrDefault(emptyMap())
        val wishlists = db.cuciMoneyDao().getAllWishlists()
        val sid = _state.value.activeSessionId
        val pinnedIds = if (sid > 0L) {
            SkillJsonListCodec.decode(asistenPrefs.getString("asisten_pinned_skills_$sid", null)).toSet()
        } else {
            emptySet()
        }
        cachedSnapshot = OrchestratorSnapshot(
            profileName = profileName,
            memoryProfile = memProfile,
            isMuted = asistenPrefs.getBoolean("asisten_muted", false),
            ttsEngineMode = TtsEngineMode.fromKey(
                asistenPrefs.getString("asisten_tts_engine_mode", TtsEngineMode.AUTO.key)
            ),
            autoLearnMemory = asistenPrefs.getBoolean("asisten_auto_learn", true),
            kgMicroQuestionsEnabled = asistenPrefs.getBoolean("asisten_kg_micro_questions", true),
            skillsEnabled = asistenPrefs.getBoolean("asisten_skills_enabled", true),
            currentExpression = "none",
            totalKronikCount = db.kronikDao().getVisibleEntries().size,
            cuciMoneyState = CuciMoneyUiState(
                books = books,
                accounts = db.cuciMoneyDao().getAllAccounts(),
                categories = db.cuciMoneyDao().getAllCategories(),
                members = db.cuciMoneyDao().getAllMembers(),
                transactions = db.cuciMoneyDao().getAllTransactions(),
                masterBudgets = db.cuciMoneyDao().getAllMasterBudgets(),
                wishlists = wishlists,
                currentBookId = activeBookId,
                lastAccByBook = lastAccMap
            ),
            linkkuState = LinkkuUiState(
                links = db.linkkuDao().getAllLinks(),
                categories = db.linkkuDao().getAllCategories()
            ),
            idekuState = IdekuUiState(
                ideas = db.idekuDao().getAll(),
                wishlists = wishlists
            ),
            dailyOsState = DailyOsUiState(
                habits = db.dailyOsDao().getAllHabits(),
                todos = db.dailyOsDao().getAllTodos()
            ),
            kontenKuState = KontenKuUiState(
                profile = db.kontenKuDao().getProfileOnce() ?: ContentProfileEntity(),
                items = db.kontenKuDao().getAllItemsOnce(),
                hooks = db.kontenKuDao().getAllHooksOnce()
            ),
            deviceLocationOptIn = asistenPrefs.getBoolean("asisten_device_location_opt_in", false),
            toolCallMode = ToolCallMode.fromKey(
                asistenPrefs.getString("asisten_tool_call_mode", ToolCallMode.AUTO.key)
            ),
            maxTokens = MaxTokensPreset.fromTokens(
                asistenPrefs.getInt("asisten_max_tokens_preset", MaxTokensPreset.NORMAL.tokens)
            ).tokens,
            isStageHidden = true,
            suppressChatAudio = false,
            isTemporaryChat = false,
            pinnedSkillIds = pinnedIds
        )
    }

    private fun buildCallSpeechIntent(context: Context): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1300L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
    }
}
