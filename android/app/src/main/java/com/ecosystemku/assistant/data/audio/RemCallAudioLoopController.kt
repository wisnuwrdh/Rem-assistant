package com.ecosystemku.assistant.data.audio

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.ecosystemku.assistant.data.network.CloudSttClient
import com.ecosystemku.assistant.domain.asisten.CallTurnEndpointHelper
import com.ecosystemku.assistant.ui.asisten.VoiceTranscriptHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import kotlin.coroutines.resume

data class CallLoopInputState(
    val isCallActive: Boolean = false,
    val isForegroundActive: Boolean = true,
    val backgroundEnabled: Boolean = false,
    val sttMode: CallSttMode = CallSttMode.SYSTEM_SPEECH,
    val twsMicMode: TwsMicMode = TwsMicMode.PHONE_MIC,
    val isMicMuted: Boolean = false,
    val isThinking: Boolean = false,
    val isSpeakingOrBusy: Boolean = false,
    val callAudioRoute: CallAudioRoute = CallAudioRoute.SPEAKER,
    val mouthLevel: Float = 0f
)

/**
 * Mengelola siklus pengenalan suara (System [SpeechRecognizer] maupun [CallVadRecorder] + [CloudSttClient])
 * dan pemantau barge-in ([CallBargeInMonitor]) di luar siklus UI Compose, sehingga Mode Telepon
 * tetap aktif saat layar mati ketika layanan latar belakang diaktifkan.
 */
class RemCallAudioLoopController(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val httpClient: OkHttpClient,
    private val audioManager: TtsAudioManager,
    private val onSendCallMessage: (String) -> Unit,
    private val onBargeIn: () -> Unit
) {
    private val _snapshot = MutableStateFlow(CallListeningSnapshot())
    val snapshot: StateFlow<CallListeningSnapshot> = _snapshot.asStateFlow()

    private var currentInput = CallLoopInputState()
    private var activeSttMode: CallSttMode = CallSttMode.SYSTEM_SPEECH
    private var activeListenSignature: String = ""
    private var activeBargeSignature: String = ""

    private var elapsedTimerJob: Job? = null
    private var listeningJob: Job? = null
    private var bargeInJob: Job? = null
    private var pendingTurnJob: Job? = null

    private var lastSentTranscript: String = ""
    private var lastSentAtMs: Long = 0L

    fun syncState(next: CallLoopInputState) {
        val wasCallActive = currentInput.isCallActive
        currentInput = next

        if (!wasCallActive && next.isCallActive) {
            lastSentTranscript = ""
            lastSentAtMs = 0L
            _snapshot.value = CallListeningSnapshot(
                handsFreeBargeInEnabled = _snapshot.value.handsFreeBargeInEnabled,
                isBackgroundServiceRunning = next.backgroundEnabled
            )
            startElapsedTimer()
        } else if (wasCallActive && !next.isCallActive) {
            stopAllLoops()
            _snapshot.value = CallListeningSnapshot(
                handsFreeBargeInEnabled = _snapshot.value.handsFreeBargeInEnabled,
                isBackgroundServiceRunning = false
            )
            return
        }

        if (!next.isCallActive) return

        _snapshot.update { it.copy(isBackgroundServiceRunning = next.backgroundEnabled) }

        val allowExecution = next.isForegroundActive || next.backgroundEnabled
        val shouldListen = allowExecution &&
            !next.isMicMuted &&
            !next.isThinking &&
            !next.isSpeakingOrBusy
        val shouldMonitorBargeIn = allowExecution &&
            _snapshot.value.handsFreeBargeInEnabled &&
            !next.isMicMuted &&
            !shouldListen &&
            (next.isThinking || next.isSpeakingOrBusy)

        val listenSig = "$shouldListen|${next.sttMode.key}|${next.twsMicMode.key}|$allowExecution|${next.backgroundEnabled}"
        if (listenSig != activeListenSignature) {
            activeListenSignature = listenSig
            activeSttMode = next.sttMode
            restartListening(shouldListen = shouldListen, clearBufferedTurn = !allowExecution || next.isMicMuted)
        }

        val bargeSig = "$shouldMonitorBargeIn|$allowExecution|${next.backgroundEnabled}"
        if (bargeSig != activeBargeSignature) {
            activeBargeSignature = bargeSig
            restartBargeIn(shouldMonitorBargeIn)
        }
    }

    fun updateMouthLevel(level: Float) {
        currentInput = currentInput.copy(mouthLevel = level)
    }

    fun toggleHandsFreeBargeIn() {
        val nextEnabled = !_snapshot.value.handsFreeBargeInEnabled
        _snapshot.update { it.copy(handsFreeBargeInEnabled = nextEnabled) }
        val allowExecution = currentInput.isCallActive &&
            (currentInput.isForegroundActive || currentInput.backgroundEnabled)
        val shouldListen = allowExecution &&
            !currentInput.isMicMuted &&
            !currentInput.isThinking &&
            !currentInput.isSpeakingOrBusy
        val shouldMonitor = allowExecution &&
            nextEnabled &&
            !currentInput.isMicMuted &&
            !shouldListen &&
            (currentInput.isThinking || currentInput.isSpeakingOrBusy)
        val bargeSig = "$shouldMonitor|${currentInput.isForegroundActive}|${currentInput.backgroundEnabled}"
        if (bargeSig != activeBargeSignature) {
            activeBargeSignature = bargeSig
            restartBargeIn(shouldMonitor)
        }
    }

    fun flushPendingTurnNow() {
        cancelPendingTurnTimer()
        val snap = _snapshot.value
        val fullUtterance = CallTurnEndpointHelper.appendSegment(
            existing = snap.pendingTurnTranscript,
            incoming = snap.liveTranscript
        )
        _snapshot.update {
            it.copy(
                pendingTurnTranscript = "",
                pendingTurnWaitMs = 0L,
                liveTranscript = ""
            )
        }
        if (fullUtterance.isNotBlank() && isCurrentlyListeningEligible()) {
            dispatchCallTranscriptIfFresh(fullUtterance)
        }
    }

    private fun isCurrentlyListeningEligible(): Boolean {
        val st = currentInput
        val allowExecution = st.isCallActive && (st.isForegroundActive || st.backgroundEnabled)
        return allowExecution && !st.isMicMuted && !st.isThinking && !st.isSpeakingOrBusy
    }

    private fun startElapsedTimer() {
        elapsedTimerJob?.cancel()
        elapsedTimerJob = scope.launch {
            while (isActive && currentInput.isCallActive) {
                delay(1_000L)
                if (!currentInput.isCallActive) break
                _snapshot.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
            }
        }
    }

    private fun stopAllLoops() {
        activeListenSignature = ""
        activeBargeSignature = ""
        elapsedTimerJob?.cancel()
        elapsedTimerJob = null
        cancelPendingTurnTimer()
        listeningJob?.cancel()
        listeningJob = null
        bargeInJob?.cancel()
        bargeInJob = null
    }

    private fun cancelPendingTurnTimer() {
        pendingTurnJob?.cancel()
        pendingTurnJob = null
    }

    private fun schedulePendingTurnFlush(combinedText: String) {
        cancelPendingTurnTimer()
        val waitMs = CallTurnEndpointHelper.computeTurnWaitMs(combinedText)
        _snapshot.update { it.copy(pendingTurnWaitMs = waitMs) }
        pendingTurnJob = scope.launch {
            delay(waitMs)
            pendingTurnJob = null
            if (!isCurrentlyListeningEligible()) return@launch
            val snap = _snapshot.value
            val finalUtterance = CallTurnEndpointHelper.appendSegment(
                existing = snap.pendingTurnTranscript,
                incoming = snap.liveTranscript
            )
            _snapshot.update {
                it.copy(
                    pendingTurnTranscript = "",
                    pendingTurnWaitMs = 0L,
                    liveTranscript = ""
                )
            }
            if (finalUtterance.isNotBlank()) {
                dispatchCallTranscriptIfFresh(finalUtterance)
            }
        }
    }

    private fun dispatchCallTranscriptIfFresh(utterance: String) {
        val clean = utterance.trim()
        if (clean.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        val isRapidDuplicate = clean.equals(lastSentTranscript, ignoreCase = true) &&
            (nowMs - lastSentAtMs) < 1_500L
        if (!isRapidDuplicate) {
            lastSentTranscript = clean
            lastSentAtMs = nowMs
            onSendCallMessage(clean)
        }
    }

    private fun restartListening(shouldListen: Boolean, clearBufferedTurn: Boolean) {
        listeningJob?.cancel()
        listeningJob = null
        if (!shouldListen) {
            if (clearBufferedTurn) {
                cancelPendingTurnTimer()
                _snapshot.update {
                    it.copy(
                        micRms = 0f,
                        isListening = false,
                        isTranscribing = false,
                        liveTranscript = "",
                        pendingTurnTranscript = "",
                        pendingTurnWaitMs = 0L
                    )
                }
            } else {
                _snapshot.update {
                    it.copy(
                        micRms = 0f,
                        isListening = false,
                        isTranscribing = false,
                        liveTranscript = ""
                    )
                }
            }
            return
        }

        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            _snapshot.update { it.copy(speechError = "Izin mikrofon diperlukan untuk Mode Telepon.") }
            return
        }

        listeningJob = scope.launch(Dispatchers.Main.immediate) {
            val hasPending = _snapshot.value.pendingTurnTranscript.isNotBlank()
            val echoGuardDelayMs = when {
                hasPending -> 60L
                currentInput.callAudioRoute == CallAudioRoute.SPEAKER -> 450L
                else -> 280L
            }
            delay(echoGuardDelayMs)
            if (!isActive || !isCurrentlyListeningEligible()) return@launch

            audioManager.prepareCallMicTurn()
            if (!isActive || !isCurrentlyListeningEligible()) return@launch

            if (!hasPending) {
                audioManager.playCallListeningCue()
                if (!isActive || !isCurrentlyListeningEligible()) return@launch
            }

            when (activeSttMode) {
                CallSttMode.CLOUD_WHISPER -> runCloudWhisperLoop()
                CallSttMode.SYSTEM_SPEECH -> runSystemSpeechLoop()
            }
        }
    }

    private suspend fun runCloudWhisperLoop() {
        if (CloudSttClient.resolveConfig() == null) {
            _snapshot.update {
                it.copy(
                    isListening = false,
                    isTranscribing = false,
                    micRms = 0f,
                    speechError = CloudSttClient.STT_MISSING_MESSAGE
                )
            }
            return
        }

        while (kotlinx.coroutines.currentCoroutineContext().isActive && isCurrentlyListeningEligible()) {
            _snapshot.update {
                it.copy(
                    isListening = true,
                    isTranscribing = false,
                    speechError = null,
                    liveTranscript = ""
                )
            }
            val preferredMic = audioManager.getPreferredBluetoothInputDevice()
            val captureRes = CallVadRecorder.recordNextUtterance(
                context = appContext,
                preferredInputDevice = preferredMic,
                onRmsLevel = { rms ->
                    _snapshot.update { it.copy(micRms = rms) }
                }
            )
            _snapshot.update { it.copy(isListening = false, micRms = 0f) }

            if (captureRes.isFailure) {
                val err = captureRes.exceptionOrNull()
                if (err is CancellationException) throw err
                _snapshot.update {
                    it.copy(speechError = err?.message ?: "Gagal merekam suara dari mikrofon.")
                }
                delay(1_200L)
                continue
            }
            val samples = captureRes.getOrNull() ?: continue

            if (samples.isEmpty()) continue
            if (!isCurrentlyListeningEligible()) break

            _snapshot.update { it.copy(isTranscribing = true, speechError = null) }
            val wavBytes = withContext(Dispatchers.Default) {
                CloudSttClient.encodePcm16ToWav(samples, CallVadStateHelpers.SAMPLE_RATE_HZ)
            }
            val sttRes = CloudSttClient.transcribeWav(httpClient, wavBytes, language = "id")
            _snapshot.update { it.copy(isTranscribing = false) }

            if (sttRes.isSuccess) {
                val clean = VoiceTranscriptHelper.normalizeAppTerms(sttRes.getOrNull().orEmpty()).trim()
                if (clean.isNotEmpty() && isCurrentlyListeningEligible()) {
                    dispatchCallTranscriptIfFresh(clean)
                    return
                }
            } else {
                val err = sttRes.exceptionOrNull()
                if (err is CancellationException) throw err
                _snapshot.update {
                    it.copy(speechError = err?.message ?: "Gagal mentranskripsi suara via Cloud STT.")
                }
                delay(1_200L)
            }
        }
    }

    private suspend fun runSystemSpeechLoop() {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _snapshot.update {
                it.copy(speechError = "Pengenal suara tidak tersedia di perangkat ini.")
            }
            return
        }

        val sr = runCatching { SpeechRecognizer.createSpeechRecognizer(appContext) }.getOrNull()
        if (sr == null) {
            _snapshot.update { it.copy(speechError = "Gagal menginisialisasi pengenal suara.") }
            return
        }

        var consecutiveBgBlocks = 0
        try {
            while (kotlinx.coroutines.currentCoroutineContext().isActive && isCurrentlyListeningEligible()) {
                val turnRes = listenSingleSystemSpeechTurn(sr)
                if (!kotlinx.coroutines.currentCoroutineContext().isActive || !isCurrentlyListeningEligible()) {
                    break
                }
                when (turnRes) {
                    is SystemSpeechOutcome.Segment -> {
                        consecutiveBgBlocks = 0
                        val combined = CallTurnEndpointHelper.appendSegment(
                            existing = _snapshot.value.pendingTurnTranscript,
                            incoming = turnRes.text
                        )
                        _snapshot.update {
                            it.copy(
                                pendingTurnTranscript = combined,
                                liveTranscript = "",
                                speechError = null
                            )
                        }
                        schedulePendingTurnFlush(combined)
                    }
                    SystemSpeechOutcome.EmptyOrTimeout -> {
                        consecutiveBgBlocks = 0
                        _snapshot.update { it.copy(liveTranscript = "") }
                        val pending = _snapshot.value.pendingTurnTranscript
                        if (pending.isNotBlank() && pendingTurnJob?.isActive != true) {
                            schedulePendingTurnFlush(pending)
                        }
                    }
                    is SystemSpeechOutcome.Error -> {
                        val isBgBlock = !currentInput.isForegroundActive &&
                            currentInput.backgroundEnabled &&
                            (turnRes.code == SpeechRecognizer.ERROR_AUDIO ||
                                turnRes.code == SpeechRecognizer.ERROR_CLIENT)
                        if (isBgBlock) {
                            consecutiveBgBlocks++
                            if (consecutiveBgBlocks >= 3) {
                                _snapshot.update {
                                    it.copy(
                                        isListening = false,
                                        micRms = 0f,
                                        speechError = "Pengenal suara HP dibatasi saat layar mati. Ganti ke Cloud STT (Whisper) di Setelan → AI & Suara."
                                    )
                                }
                                break
                            }
                        } else {
                            consecutiveBgBlocks = 0
                        }

                        if (turnRes.fatalMessage != null) {
                            _snapshot.update { it.copy(speechError = turnRes.fatalMessage) }
                            if (turnRes.code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) break
                            delay(900L)
                        } else {
                            delay(450L)
                        }
                    }
                }
            }
        } finally {
            _snapshot.update { it.copy(isListening = false, micRms = 0f) }
            runCatching {
                sr.cancel()
                sr.destroy()
            }
        }
    }

    private sealed interface SystemSpeechOutcome {
        data class Segment(val text: String) : SystemSpeechOutcome
        data object EmptyOrTimeout : SystemSpeechOutcome
        data class Error(val code: Int, val fatalMessage: String? = null) : SystemSpeechOutcome
    }

    private suspend fun listenSingleSystemSpeechTurn(sr: SpeechRecognizer): SystemSpeechOutcome {
        return suspendCancellableCoroutine { cont ->
            var settled = false
            fun finish(outcome: SystemSpeechOutcome) {
                if (!settled) {
                    settled = true
                    _snapshot.update { it.copy(isListening = false, micRms = 0f) }
                    if (cont.isActive) cont.resume(outcome)
                }
            }

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (settled) return
                    _snapshot.update { it.copy(isListening = true, speechError = null) }
                }

                override fun onBeginningOfSpeech() {
                    if (settled) return
                    _snapshot.update { it.copy(isListening = true) }
                    if (pendingTurnJob != null) {
                        cancelPendingTurnTimer()
                        _snapshot.update { it.copy(pendingTurnWaitMs = 0L) }
                    }
                }

                override fun onRmsChanged(rmsdB: Float) {
                    if (settled) return
                    val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _snapshot.update { it.copy(micRms = norm) }
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    if (settled) return
                    _snapshot.update { it.copy(isListening = false, micRms = 0f) }
                }

                override fun onError(error: Int) {
                    if (settled) return
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> finish(SystemSpeechOutcome.EmptyOrTimeout)
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            finish(SystemSpeechOutcome.Error(error, "Izin mikrofon diperlukan untuk Mode Telepon."))
                        SpeechRecognizer.ERROR_AUDIO ->
                            finish(SystemSpeechOutcome.Error(error, "Gagal merekam audio dari mikrofon."))
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            finish(SystemSpeechOutcome.Error(error, "Koneksi pengenal suara bermasalah, mencoba ulang…"))
                        else -> finish(SystemSpeechOutcome.Error(error, null))
                    }
                }

                override fun onResults(results: Bundle?) {
                    if (settled) return
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                    val liveFallback = _snapshot.value.liveTranscript
                    val segment = VoiceTranscriptHelper.pickBestCandidate(matches, scores)
                        .ifBlank { VoiceTranscriptHelper.normalizeAppTerms(liveFallback) }
                        .trim()
                    if (segment.isNotEmpty()) {
                        finish(SystemSpeechOutcome.Segment(segment))
                    } else {
                        finish(SystemSpeechOutcome.EmptyOrTimeout)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (settled) return
                    val rawPartial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (rawPartial.isNotEmpty()) {
                        if (pendingTurnJob != null) {
                            cancelPendingTurnTimer()
                            _snapshot.update { it.copy(pendingTurnWaitMs = 0L) }
                        }
                        _snapshot.update {
                            it.copy(liveTranscript = VoiceTranscriptHelper.normalizeAppTerms(rawPartial))
                        }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            cont.invokeOnCancellation {
                settled = true
                runCatching { sr.cancel() }
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1300L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500L)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            }

            runCatching {
                sr.startListening(intent)
            }.onFailure { err ->
                finish(SystemSpeechOutcome.Error(SpeechRecognizer.ERROR_CLIENT, err.message ?: "Gagal menyalakan mikrofon."))
            }
        }
    }

    private fun restartBargeIn(shouldMonitor: Boolean) {
        bargeInJob?.cancel()
        bargeInJob = null
        if (!shouldMonitor) return
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        bargeInJob = scope.launch {
            delay(if (currentInput.isSpeakingOrBusy) 220L else 80L)
            if (!isActive) return@launch
            CallBargeInMonitor.monitorUntilBargeIn(
                context = appContext,
                routeProvider = { currentInput.callAudioRoute },
                isRemVocalizingProvider = { currentInput.isSpeakingOrBusy },
                remMouthLevelProvider = { currentInput.mouthLevel },
                onBargeInDetected = {
                    withContext(Dispatchers.Main.immediate) {
                        onBargeIn()
                    }
                }
            )
        }
    }
}
