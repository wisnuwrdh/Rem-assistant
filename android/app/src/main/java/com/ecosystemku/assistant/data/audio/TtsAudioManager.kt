package com.ecosystemku.assistant.data.audio

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.ecosystemku.assistant.R
import com.ecosystemku.assistant.data.local.ApiKeyStore
import com.ecosystemku.assistant.data.network.ChatTurnDto
import com.ecosystemku.assistant.data.network.DirectLlmClient
import com.ecosystemku.assistant.data.network.SseTagParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

internal data class PiperChunkRequest(
    val text: String,
    val languageCode: String
)

@OptIn(UnstableApi::class)
class TtsAudioManager(
    context: Context,
    private val httpClient: OkHttpClient
) {
    private val ttsHttpClient: OkHttpClient = httpClient.newBuilder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .build()
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val playbackGen = AtomicInteger(0)
    private var activeFetchJob: Job? = null
    private var activeBundledClip: String? = null
    private var fallbackPlayer: MediaPlayer? = null

    private val callAudioRouter = CallAudioRouter(appContext)
    private val inMemoryWavRegistry = InMemoryWavRegistry()
    private val localPiperStore = LocalPiperModelStore(appContext)
    private val localPiperEngine = LocalPiperEngineHolder.acquire {
        LocalPiperTtsEngine(
            onBeforeNativeInit = { path -> localPiperStore.beginNativeInitAttempt(path) },
            onNativeInitSuccess = { localPiperStore.markNativeInitSuccess() },
            onNativeInitKotlinFailure = { localPiperStore.markNativeInitKotlinFailure() }
        )
    }
    private var engineReleased = false
    private var idleUnloadJob: Job? = null
    private val memoryCallbacks = object : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                unloadLocalPiperIfIdle(minIdleMs = TRIM_UNLOAD_MIN_IDLE_MS)
            }
        }

        override fun onConfigurationChanged(newConfig: Configuration) = Unit

        override fun onLowMemory() {
            unloadLocalPiperIfIdle(minIdleMs = TRIM_UNLOAD_MIN_IDLE_MS)
        }
    }
    private val audioTrackLock = Any()
    private val spokenTrackerLock = Any()

    @Volatile
    private var activeSpokenGen: Int = -1
    private val exoChunkTextsByGen = mutableMapOf<Int, MutableMap<Int, String>>()
    private val spokenChunksForActiveGen = mutableListOf<String>()

    @Volatile
    private var activeAudioTrack: AudioTrack? = null

    @Volatile
    private var isLocalTrackPlaying: Boolean = false

    @Volatile
    private var isExoActiveSnapshot: Boolean = false

    private fun resetSpokenTracker(gen: Int) {
        synchronized(spokenTrackerLock) {
            activeSpokenGen = gen
            exoChunkTextsByGen.clear()
            spokenChunksForActiveGen.clear()
        }
    }

    private fun recordSpokenChunk(gen: Int, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        synchronized(spokenTrackerLock) {
            if (gen != playbackGen.get()) return
            if (activeSpokenGen != gen) {
                activeSpokenGen = gen
                spokenChunksForActiveGen.clear()
            }
            if (spokenChunksForActiveGen.lastOrNull() != clean) {
                spokenChunksForActiveGen.add(clean)
            }
        }
    }

    private fun registerExoChunkText(gen: Int, chunkIndex: Int, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        synchronized(spokenTrackerLock) {
            exoChunkTextsByGen.getOrPut(gen) { mutableMapOf() }[chunkIndex] = clean
        }
    }

    private fun markActiveExoMediaItemSpoken() {
        val item = exoPlayer.currentMediaItem ?: return
        val mediaId = item.mediaId
        if (!mediaId.startsWith("mem_")) return
        val parts = mediaId.split('_')
        if (parts.size < 3) return
        val gen = parts[1].toIntOrNull() ?: return
        val chunkIdx = parts[2].toIntOrNull() ?: return
        val chunkText = synchronized(spokenTrackerLock) {
            exoChunkTextsByGen[gen]?.get(chunkIdx)
        } ?: return
        recordSpokenChunk(gen, chunkText)
    }

    fun getSpokenTextSnapshot(): String = synchronized(spokenTrackerLock) {
        spokenChunksForActiveGen.joinToString(" ").trim()
    }
    private var prewarmJob: Job? = null

    @Volatile
    private var engineMode: TtsEngineMode = TtsEngineMode.AUTO

    @Volatile
    private var isCallModeActive: Boolean = false

    @Volatile
    private var isCallStreamFeeding: Boolean = false

    @Volatile
    private var isCallTtsFetching: Boolean = false

    @Volatile
    private var streamInCall: Boolean = false

    @Volatile
    private var streamFallbackClip: String? = null
    private var callStreamJob: Job? = null
    private var callSentenceChannel: Channel<String>? = null
    private val _isCallAudioBusy = MutableStateFlow(false)
    val isCallAudioBusy: StateFlow<Boolean> = _isCallAudioBusy.asStateFlow()

    val callAudioRoute: StateFlow<CallAudioRoute> = callAudioRouter.currentRoute

    var onTtsError: ((String) -> Unit)? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _mouthLevel = MutableStateFlow(0f)
    val mouthLevel: StateFlow<Float> = _mouthLevel.asStateFlow()

    init {
        RemMediaControllerHost.registerChatAudioManager(this)
        appContext.registerComponentCallbacks(memoryCallbacks)
        scope.launch {
            callAudioRouter.requiresCommunicationUsage.collect {
                if (isCallModeActive) {
                    applyPlayerAudioUsage(inCall = true)
                }
            }
        }
    }

    private val rmsSink = object : TeeAudioProcessor.AudioBufferSink {
        @Volatile
        private var pcmEncoding: Int = C.ENCODING_PCM_16BIT
        private var smoothedLevel: Double = 0.0

        override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
            pcmEncoding = encoding
            smoothedLevel = 0.0
            _mouthLevel.value = 0f
        }

        override fun handleBuffer(buffer: ByteBuffer) {
            val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val isFloat = pcmEncoding == C.ENCODING_PCM_FLOAT
            val bytesPerSample = if (isFloat) 4 else 2
            val sampleCount = dup.remaining() / bytesPerSample
            if (sampleCount <= 0) return

            var sumSq = 0.0
            val step = maxOf(1, sampleCount / 128)
            var sampled = 0
            var i = 0
            while (i < sampleCount) {
                val sample = if (isFloat) {
                    dup.getFloat(i * 4).toDouble().coerceIn(-1.0, 1.0)
                } else {
                    dup.getShort(i * 2).toDouble() / 32768.0
                }
                sumSq += sample * sample
                sampled++
                i += step
            }
            val rms = if (sampled > 0) sqrt(sumSq / sampled) else 0.0
            // Skala dB logaritmik (-40 dB .. -14 dB) agar bukaan mulut setara Web Audio FFT di PWA
            val db = 20.0 * log10(maxOf(rms, 1e-6))
            val rawLevel = ((db + 40.0) / 26.0).coerceIn(0.0, 1.0)
            smoothedLevel = if (rawLevel > smoothedLevel) {
                smoothedLevel + (rawLevel - smoothedLevel) * 0.80
            } else {
                smoothedLevel + (rawLevel - smoothedLevel) * 0.35
            }
            val normalized = if (smoothedLevel < 0.03) 0f else smoothedLevel.toFloat()
            val prev = _mouthLevel.value
            if ((normalized == 0f && prev != 0f) || abs(normalized - prev) >= 0.02f) {
                _mouthLevel.value = normalized
            }
        }
    }

    private val exoPlayer: ExoPlayer = run {
        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(TeeAudioProcessor(rmsSink)))
                    .build()
            }
        }

        ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(RoutingAudioDataSourceFactory(appContext, inMemoryWavRegistry))
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .build()
            .apply {
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                            activeBundledClip = null
                            val streamStillProducing = isCallStreamFeeding || callStreamJob?.isActive == true
                            if (!streamStillProducing && !isLocalTrackPlaying) {
                                _isSpeaking.value = false
                                _mouthLevel.value = 0f
                            }
                        }
                        updateExoActiveSnapshot()
                        refreshCallAudioBusy()
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying) {
                            _isSpeaking.value = true
                            markActiveExoMediaItemSpoken()
                        }
                        updateExoActiveSnapshot()
                        refreshCallAudioBusy()
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        if (exoPlayer.isPlaying) {
                            markActiveExoMediaItemSpoken()
                        }
                    }

                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        Log.e(TAG, "ExoPlayer error: ${error.errorCodeName}", error)
                        val failedClip = activeBundledClip
                        activeBundledClip = null
                        _isSpeaking.value = false
                        _mouthLevel.value = 0f
                        updateExoActiveSnapshot()
                        refreshCallAudioBusy()
                        if (failedClip != null) {
                            playAssetViaMediaPlayer(failedClip)
                        }
                    }
                })
            }
    }

    @Volatile
    private var isTtsMuted: Boolean = false

    @Volatile
    private var isClipMuted: Boolean = false

    @Volatile
    private var isChatAudioSuppressed: Boolean = false

    private fun isEffectiveTtsMuted(inCall: Boolean = isCallModeActive): Boolean =
        shouldSuppressChatAudio(isTtsMuted, isChatAudioSuppressed, inCall)

    private fun isEffectiveClipMuted(): Boolean =
        isClipMuted || (!isCallModeActive && isChatAudioSuppressed)

    private fun updateExoActiveSnapshot() {
        isExoActiveSnapshot = (exoPlayer.playbackState == Player.STATE_READY && exoPlayer.playWhenReady) ||
            exoPlayer.playbackState == Player.STATE_BUFFERING
    }

    private fun refreshCallAudioBusy() {
        _isCallAudioBusy.value = computeCallAudioBusy(
            isStreamFeeding = isCallStreamFeeding,
            isFetching = isCallTtsFetching,
            isExoActive = isExoActiveSnapshot,
            isLocalTrackActive = isLocalTrackPlaying
        )
    }

    private fun resolveConfiguredCandidates(): List<Pair<TtsProvider, TtsProviderConfig>> =
        TtsProviderRegistry.resolveCandidates(engineMode) { id ->
            ApiKeyStore.getTtsProviderConfig(id, appContext)
        }

    fun getLocalPiperStatus(): LocalPiperModelStatus = localPiperStore.readStatus()

    fun isLocalPiperPrimary(): Boolean {
        val hasCloud = resolveConfiguredCandidates().isNotEmpty()
        val localInstalled = localPiperStore.readStatus().isInstalled
        return shouldUseLocalPiperPrimary(engineMode, hasCloud, localInstalled)
    }

    fun isSpeechTtsReady(): Boolean {
        if (engineMode == TtsEngineMode.CLIPS_ONLY) return false
        return resolveConfiguredCandidates().isNotEmpty() ||
            ((engineMode == TtsEngineMode.LOCAL_PIPER || engineMode == TtsEngineMode.AUTO) &&
                localPiperStore.readStatus().isInstalled)
    }

    fun prewarmLocalPiperIfReady() {
        val status = localPiperStore.readStatus()
        if (!shouldPrewarmLocalPiper(engineMode, status.isInstalled)) return
        val modelDirPath = status.modelDirPath ?: return
        val quarantineReason = localPiperStore.consumeCrashLoopIfPending(modelDirPath)
        if (quarantineReason != null) {
            Log.w(TAG, "Auto pre-warm Piper lokal dilewati: $quarantineReason")
            return
        }
        if (prewarmJob?.isActive == true) return
        prewarmJob = scope.launch(Dispatchers.IO) {
            val dir = File(modelDirPath)
            localPiperEngine.ensureInitialized(dir, TtsLanguagePreset.INDONESIAN)
                .onSuccess {
                    if (status.hasEnglishModel) {
                        localPiperEngine.ensureInitialized(dir, TtsLanguagePreset.ENGLISH)
                            .onFailure { err ->
                                Log.w(TAG, "Gagal pre-warm model EN Piper lokal: ${err.message}")
                            }
                    }
                    scheduleIdleUnload()
                }
                .onFailure { err ->
                    Log.w(TAG, "Gagal pre-warm Piper lokal: ${err.message}")
                }
        }
    }

    /**
     * Melepas model Piper dari memori setelah [LOCAL_PIPER_IDLE_UNLOAD_MS] tanpa dipakai agar
     * proses tidak jadi sasaran empuk pembunuhan memori di background. Model dimuat ulang
     * otomatis (lazy) pada sintesis berikutnya.
     */
    private fun scheduleIdleUnload() {
        idleUnloadJob?.cancel()
        idleUnloadJob = scope.launch {
            while (true) {
                delay(LOCAL_PIPER_IDLE_UNLOAD_MS)
                if (localPiperEngine.unloadIfIdle(LOCAL_PIPER_IDLE_UNLOAD_MS)) {
                    Log.i(TAG, "Model Piper lokal dilepas karena idle.")
                    break
                }
            }
        }
    }

    private fun unloadLocalPiperIfIdle(minIdleMs: Long) {
        if (engineReleased) return
        val busy = _isSpeaking.value ||
            isLocalTrackPlaying ||
            activeFetchJob?.isActive == true ||
            callStreamJob?.isActive == true
        if (busy) return
        scope.launch {
            if (localPiperEngine.unloadIfIdle(minIdleMs)) {
                Log.i(TAG, "Model Piper lokal dilepas (trim memori).")
            }
        }
    }

    suspend fun importLocalPiperModel(uri: Uri): Result<LocalPiperModelStatus> {
        prewarmJob?.cancel()
        prewarmJob = null
        val res = localPiperStore.importFromUri(uri) {
            withContext(Dispatchers.Main.immediate) {
                stopTtsImmediateInternal()
            }
            localPiperEngine.unload()
        }
        val status = res.getOrElse { return Result.failure(it) }
        val modelDirPath = status.modelDirPath
        if (modelDirPath != null) {
            val dir = File(modelDirPath)
            val initIdRes = localPiperEngine.ensureInitialized(dir, TtsLanguagePreset.INDONESIAN)
            if (initIdRes.isFailure) {
                val err = initIdRes.exceptionOrNull()
                    ?: IllegalStateException("Gagal memuat mesin Piper lokal setelah impor.")
                return Result.failure(err)
            }
            if (status.hasEnglishModel) {
                val initEnRes = localPiperEngine.ensureInitialized(dir, TtsLanguagePreset.ENGLISH)
                if (initEnRes.isFailure) {
                    val err = initEnRes.exceptionOrNull()
                        ?: IllegalStateException("Gagal memuat model Inggris (rem_en.onnx) setelah impor.")
                    return Result.failure(err)
                }
            }
        }
        return Result.success(status)
    }

    suspend fun deleteLocalPiperModel(): LocalPiperModelStatus {
        prewarmJob?.cancel()
        prewarmJob = null
        return localPiperStore.deleteModel {
            withContext(Dispatchers.Main.immediate) {
                stopTtsImmediateInternal()
            }
            localPiperEngine.unload()
        }
    }

    fun getActiveProviderAndConfig(): Pair<TtsProvider, TtsProviderConfig>? =
        resolveConfiguredCandidates().firstOrNull()

    fun getActiveLanguageCode(): String =
        if (isLocalPiperPrimary()) {
            TtsLanguagePreset.INDONESIAN
        } else {
            getActiveProviderAndConfig()?.second?.languageCode ?: TtsLanguagePreset.INDONESIAN
        }

    fun getCallEngineLabel(): String {
        if (isTtsMuted) return "Suara Dibisukan"
        if (isLocalPiperPrimary()) {
            return if (localPiperStore.readStatus().hasEnglishModel) {
                "Lokal · Piper (ID+EN)"
            } else {
                "Lokal · Piper"
            }
        }
        val active = getActiveProviderAndConfig()
        return if (active != null) {
            "${active.first.spec.displayName} · Cloud"
        } else {
            "Klip Bawaan"
        }
    }

    fun setCallTwsMicMode(mode: TwsMicMode) {
        callAudioRouter.setTwsMicMode(mode)
    }

    suspend fun prepareCallMicTurn(): Boolean = callAudioRouter.prepareMicTurnForBluetooth()

    suspend fun playCallListeningCue() {
        if (!isCallModeActive || isEffectiveTtsMuted(inCall = true)) return
        CallEarconPlayer.playWavResource(
            context = appContext,
            rawResId = R.raw.call_start_listening,
            useCommunicationUsage = callAudioRouter.requiresCommunicationUsage.value
        )
    }

    fun notifyCallSpeakingTurnStarting() {
        callAudioRouter.onSpeakingTurnStarting()
    }

    fun getPreferredBluetoothInputDevice(): android.media.AudioDeviceInfo? =
        callAudioRouter.getPreferredBluetoothInputDevice()

    fun enterCallMode(preferSpeakerWhenNoExternal: Boolean = true) {
        isCallModeActive = true
        scope.launch {
            stopImmediateInternal()
            callAudioRouter.enterCallMode(preferSpeakerWhenNoExternal)
            applyPlayerAudioUsage(inCall = true)
        }
    }

    fun setCallSpeaker(speakerOn: Boolean) {
        if (isCallModeActive) {
            callAudioRouter.setSpeakerEnabled(speakerOn)
            applyPlayerAudioUsage(inCall = true)
        }
    }

    fun toggleCallOutputRoute() {
        if (isCallModeActive) {
            callAudioRouter.toggleOutputRoute()
            applyPlayerAudioUsage(inCall = true)
        }
    }

    fun exitCallMode() {
        isCallModeActive = false
        resetSpokenTracker(-1)
        scope.launch {
            stopImmediateInternal()
            applyPlayerAudioUsage(inCall = false)
            callAudioRouter.exitCallMode()
        }
    }

    private var lastExoUsage: Int = C.USAGE_MEDIA
    private var lastExoHandleAudioFocus: Boolean = true

    private fun applyPlayerAudioUsage(inCall: Boolean) {
        val (exoUsage, handleAudioFocus) = resolveExoAudioConfig(
            inCall = inCall,
            requiresCommunicationUsage = callAudioRouter.requiresCommunicationUsage.value
        )
        if (exoUsage == lastExoUsage && handleAudioFocus == lastExoHandleAudioFocus) return
        lastExoUsage = exoUsage
        lastExoHandleAudioFocus = handleAudioFocus
        exoPlayer.setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .setUsage(exoUsage)
                .build(),
            handleAudioFocus
        )
    }

    private fun enqueueInMemoryAudioChunk(
        gen: Int,
        chunkIndex: Int,
        bytes: ByteArray,
        ext: String,
        replacePlaylist: Boolean = false,
        spokenText: String = ""
    ) {
        activeBundledClip = null
        releaseFallbackPlayer()
        if (spokenText.isNotBlank()) {
            registerExoChunkText(gen, chunkIndex, spokenText)
        }
        val memUri = inMemoryWavRegistry.register(gen, chunkIndex, bytes, ext = ext)
        val item = MediaItem.Builder()
            .setUri(memUri)
            .setMediaId("mem_${gen}_${chunkIndex}")
            .build()
        if (replacePlaylist ||
            exoPlayer.playbackState == Player.STATE_IDLE ||
            exoPlayer.playbackState == Player.STATE_ENDED
        ) {
            exoPlayer.setPlaybackParameters(PlaybackParameters.DEFAULT)
            exoPlayer.setMediaItem(item)
            exoPlayer.prepare()
            exoPlayer.play()
        } else {
            exoPlayer.addMediaItem(item)
        }
        updateExoActiveSnapshot()
    }

    fun startCallSpeechStream() = startSpeechStream(inCall = true)

    fun startSpeechStream(inCall: Boolean) {
        if (isEffectiveTtsMuted(inCall)) return
        if (inCall && !isCallModeActive) return
        if (!isSpeechTtsReady()) return

        if (inCall) {
            callAudioRouter.onSpeakingTurnStarting()
            applyPlayerAudioUsage(inCall = true)
        }
        RemMediaControllerHost.pauseForChatTts()
        stopTtsImmediateInternal()
        val myGen = playbackGen.incrementAndGet()
        resetSpokenTracker(myGen)
        val channel = Channel<String>(Channel.UNLIMITED)
        callSentenceChannel = channel
        streamInCall = inCall
        streamFallbackClip = null
        isCallStreamFeeding = inCall
        if (inCall) {
            _isCallAudioBusy.value = true
        }

        val useLocalDirectly = isLocalPiperPrimary()
        val allowRuntimeFailover = engineMode == TtsEngineMode.AUTO &&
            !useLocalDirectly &&
            localPiperStore.readStatus().isInstalled

        callStreamJob = scope.launch {
            var anyAudioQueued = false
            var lastErrorMsg: String? = null
            var abortedOnInitialError = false
            var switchedToLocalFailover = false
            var pendingFailoverText = ""

            fun isStreamAborted(): Boolean =
                isEffectiveTtsMuted(inCall) || myGen != playbackGen.get() || (inCall && !isCallModeActive)

            try {
                if (useLocalDirectly) {
                    val localRes = streamChannelWithLocalPiper(
                        myGen = myGen,
                        inCall = inCall,
                        initialBatch = null,
                        channel = channel
                    )
                    anyAudioQueued = localRes.isSuccess
                    if (localRes.isFailure) {
                        lastErrorMsg = localRes.exceptionOrNull()?.message
                            ?: "Gagal menyintesis suara Piper Lokal."
                    }
                } else {
                    val pulledBatches = java.util.Collections.synchronizedList(mutableListOf<String>())
                    val pipelineRes = CloudTtsPipeline.execute(
                        isAborted = ::isStreamAborted,
                        produceRequests = { emit ->
                            val defaultLang = getActiveLanguageCode()
                            for (firstSentence in channel) {
                                if (isStreamAborted()) break
                                val batchBuilder = StringBuilder(firstSentence.trim())
                                while (batchBuilder.length < 420) {
                                    val extra = channel.tryReceive().getOrNull()?.trim() ?: break
                                    if (extra.isNotBlank()) {
                                        if (batchBuilder.isNotEmpty()) batchBuilder.append(' ')
                                        batchBuilder.append(extra)
                                    }
                                }
                                val batchText = batchBuilder.toString()
                                if (batchText.isBlank()) continue
                                pulledBatches.add(batchText)

                                val segments = SseTagParser.extractSpeechSegments(batchText, defaultLang)
                                for (seg in segments) {
                                    if (isStreamAborted()) break
                                    val normalized = IndonesianTtsNormalizer.normalizeForLanguage(seg.text, seg.languageCode)
                                    if (!hasSpeakableContent(normalized)) continue
                                    val subChunks = SseTagParser.splitForTts(
                                        text = normalized,
                                        minLen = 28,
                                        maxChunks = 16,
                                        maxTotalChars = 4000
                                    )
                                    for (sub in subChunks) {
                                        if (isStreamAborted()) break
                                        if (!hasSpeakableContent(sub)) continue
                                        emit(CloudTtsChunkRequest(text = sub, languageCode = seg.languageCode))
                                    }
                                }
                            }
                        },
                        synthesize = { req -> synthesizeWithFailover(req.text, req.languageCode) },
                        onChunkReady = { chunkIndex, req, payload ->
                            if (isStreamAborted()) {
                                false
                            } else {
                                enqueueInMemoryAudioChunk(
                                    gen = myGen,
                                    chunkIndex = chunkIndex,
                                    bytes = payload.bytes,
                                    ext = payload.extension,
                                    replacePlaylist = chunkIndex == 0,
                                    spokenText = req.text
                                )
                                true
                            }
                        }
                    )

                    anyAudioQueued = pipelineRes.anyQueued
                    if (pipelineRes.lastError != null) {
                        lastErrorMsg = pipelineRes.lastError.message ?: "Gagal menyintesis suara Cloud TTS."
                    }
                    if (pipelineRes.abortedOnInitialFailure) {
                        if (allowRuntimeFailover) {
                            switchedToLocalFailover = true
                            pendingFailoverText = synchronized(pulledBatches) {
                                pulledBatches.joinToString(" ")
                            }
                        } else {
                            abortedOnInitialError = true
                        }
                    }

                    if (switchedToLocalFailover && !isStreamAborted()) {
                        val localRes = streamChannelWithLocalPiper(
                            myGen = myGen,
                            inCall = inCall,
                            initialBatch = pendingFailoverText,
                            channel = channel
                        )
                        if (localRes.isSuccess) {
                            anyAudioQueued = true
                            lastErrorMsg = null
                        } else {
                            lastErrorMsg = localRes.exceptionOrNull()?.message ?: lastErrorMsg
                        }
                    }
                }
            } finally {
                if (myGen == playbackGen.get()) {
                    isCallStreamFeeding = false
                    if (abortedOnInitialError) {
                        channel.close()
                    }
                    callSentenceChannel = null
                    callStreamJob = null
                    val exoEnded = exoPlayer.playbackState == Player.STATE_ENDED ||
                        exoPlayer.playbackState == Player.STATE_IDLE
                    if (exoEnded && !isLocalTrackPlaying && activeBundledClip == null) {
                        _isSpeaking.value = false
                        _mouthLevel.value = 0f
                    }
                    refreshCallAudioBusy()
                    if (!anyAudioQueued && !isEffectiveTtsMuted(inCall)) {
                        lastErrorMsg?.let { onTtsError?.invoke(it) }
                        val fb = streamFallbackClip
                        if (!inCall && !fb.isNullOrBlank()) {
                            playBundledAssetClip(fb)
                        }
                    }
                }
            }
        }
    }

    fun enqueueCallSentence(sentence: String) = enqueueSpeechSentence(sentence)

    fun enqueueSpeechSentence(sentence: String) {
        if (isEffectiveTtsMuted(streamInCall) || sentence.isBlank()) return
        if (streamInCall && !isCallModeActive) return
        callSentenceChannel?.trySend(sentence)
    }

    fun finishCallSpeechStream(tailText: String?) = finishSpeechStream(tailText, fallbackClip = null)

    fun finishSpeechStream(tailText: String?, fallbackClip: String? = null) {
        streamFallbackClip = fallbackClip
        val ch = callSentenceChannel
        if (ch != null) {
            if (!tailText.isNullOrBlank() && !isEffectiveTtsMuted(streamInCall) && (!streamInCall || isCallModeActive)) {
                ch.trySend(tailText)
            }
            ch.close()
        } else {
            isCallStreamFeeding = false
            refreshCallAudioBusy()
            if (!streamInCall && !fallbackClip.isNullOrBlank()) {
                playBundledAssetClip(fallbackClip)
            }
        }
    }

    fun setEngineMode(mode: TtsEngineMode) {
        engineMode = mode
    }

    suspend fun playTestSample(
        providerId: TtsProviderId,
        profileName: String = ""
    ): Result<Unit> {
        val provider = TtsProviderRegistry.get(providerId)
        val config = ApiKeyStore.getTtsProviderConfig(providerId, appContext)
        if (!provider.isConfigured(config)) {
            val missing = if (config.apiKey.isBlank()) {
                "API Key ${provider.spec.displayName} belum diisi."
            } else if (provider.spec.requiresVoiceId && config.voiceId.isBlank()) {
                "Voice ID ${provider.spec.displayName} belum diisi."
            } else {
                "Base URL ${provider.spec.displayName} harus diawali http:// atau https://"
            }
            return Result.failure(IllegalStateException(missing))
        }

        val sampleText = provider.buildTestSampleText(config.languageCode, profileName)
        RemMediaControllerHost.pauseForChatTts()
        stopTtsImmediateInternal()
        val myGen = playbackGen.incrementAndGet()
        val res = provider.synthesize(
            httpClient = ttsHttpClient,
            request = TtsSynthesisRequest(
                text = sampleText,
                languageCode = config.languageCode,
                config = config
            )
        )
        return res.mapCatching { payload ->
            if (myGen != playbackGen.get()) {
                throw IllegalStateException("Pemutaran uji dibatalkan.")
            }
            enqueueInMemoryAudioChunk(
                gen = myGen,
                chunkIndex = 0,
                bytes = payload.bytes,
                ext = payload.extension,
                replacePlaylist = true
            )
        }
    }

    suspend fun playLocalPiperTestSample(
        profileName: String = "",
        bilingual: Boolean = false
    ): Result<Unit> {
        val status = localPiperStore.readStatus()
        val modelDirPath = status.modelDirPath
        if (!status.isInstalled || modelDirPath == null) {
            return Result.failure(
                IllegalStateException("Model Piper lokal belum terpasang. Impor paket .zip terlebih dahulu.")
            )
        }
        if (bilingual && !status.hasEnglishModel) {
            return Result.failure(
                IllegalStateException("Model bahasa Inggris (rem_en.onnx) belum terpasang di paket Piper.")
            )
        }
        val cleanName = profileName.trim()
        val sampleChunks = if (bilingual) {
            val idIntro = if (cleanName.isNotBlank()) {
                "Halo Tuan $cleanName, suara dwibahasa Piper Rem aktif."
            } else {
                "Halo Tuan, suara dwibahasa Piper Rem aktif."
            }
            listOf(
                PiperChunkRequest(
                    text = IndonesianTtsNormalizer.normalize(idIntro, applyForeignPronunciation = true),
                    languageCode = TtsLanguagePreset.INDONESIAN
                ),
                PiperChunkRequest(
                    text = "Hello! My English voice is ready to practice with you anytime.",
                    languageCode = TtsLanguagePreset.ENGLISH
                )
            )
        } else {
            val idOnly = if (cleanName.isNotBlank()) {
                "Halo Tuan $cleanName, suara offline Piper Rem aktif dan siap menemani."
            } else {
                "Halo Tuan, suara offline Piper Rem aktif dan siap menemani."
            }
            listOf(
                PiperChunkRequest(
                    text = IndonesianTtsNormalizer.normalize(idOnly, applyForeignPronunciation = true),
                    languageCode = TtsLanguagePreset.INDONESIAN
                )
            )
        }

        RemMediaControllerHost.pauseForChatTts()
        withContext(Dispatchers.Main.immediate) {
            stopTtsImmediateInternal()
            activeBundledClip = null
            releaseFallbackPlayer()
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            updateExoActiveSnapshot()
        }
        val myGen = playbackGen.incrementAndGet()
        localPiperStore.clearInitFailure()
        val modelDir = File(modelDirPath)
        val audios = mutableListOf<LocalPiperAudio>()
        for (chunk in sampleChunks) {
            val synthRes = localPiperEngine.synthesize(
                cleanText = chunk.text,
                modelDir = modelDir,
                languageCode = chunk.languageCode
            )
            val audio = synthRes.getOrElse { return Result.failure(it) }
            audios += audio
        }
        scheduleIdleUnload()
        if (myGen != playbackGen.get()) {
            return Result.failure(IllegalStateException("Pemutaran uji dibatalkan."))
        }
        activeFetchJob = scope.launch(Dispatchers.IO) {
            try {
                val queue = Channel<LocalPiperAudio>(audios.size.coerceAtLeast(1))
                for (audio in audios) {
                    queue.send(audio)
                }
                queue.close()
                playAudioQueueWithTrack(
                    myGen = myGen,
                    inCall = isCallModeActive,
                    queue = queue,
                    ignoreMute = true
                )
            } finally {
                if (myGen == playbackGen.get() && activeBundledClip == null) {
                    _isSpeaking.value = false
                    _mouthLevel.value = 0f
                    refreshCallAudioBusy()
                }
            }
        }
        return Result.success(Unit)
    }

    fun setTtsMuted(muted: Boolean) {
        isTtsMuted = muted
        if (muted) {
            stopTts()
        }
    }

    fun setClipMuted(muted: Boolean) {
        isClipMuted = muted
        if (muted) {
            stopClip()
        }
    }

    fun setChatAudioSuppressed(suppressed: Boolean) {
        isChatAudioSuppressed = suppressed
        if (suppressed && !isCallModeActive) {
            stopTts()
            stopClip()
        }
    }

    fun setMuted(muted: Boolean) {
        setTtsMuted(muted)
        setClipMuted(muted)
    }

    fun playTts(
        text: String,
        targetLanguage: String = "",
        needsTranslation: Boolean = false,
        fallbackClip: String? = null,
        fallbackIndonesianText: String = text
    ) {
        val inCallSnapshot = isCallModeActive
        if (isEffectiveTtsMuted(inCallSnapshot) || text.isBlank()) {
            if (!fallbackClip.isNullOrBlank()) {
                playBundledAssetClip(fallbackClip)
            }
            return
        }

        if (engineMode == TtsEngineMode.CLIPS_ONLY || !isSpeechTtsReady()) {
            if (!fallbackClip.isNullOrBlank()) {
                playBundledAssetClip(fallbackClip)
            }
            return
        }

        RemMediaControllerHost.pauseForChatTts()
        stopTtsImmediateInternal()
        val myGen = playbackGen.incrementAndGet()
        resetSpokenTracker(myGen)
        val active = getActiveProviderAndConfig()
        val useLocalDirectly = isLocalPiperPrimary()
        val allowRuntimeFailover = engineMode == TtsEngineMode.AUTO &&
            !useLocalDirectly &&
            localPiperStore.readStatus().isInstalled
        val resolvedLang = TtsLanguagePreset.normalizeCode(
            targetLanguage,
            fallback = active?.second?.languageCode ?: TtsLanguagePreset.INDONESIAN
        )
        isCallTtsFetching = inCallSnapshot
        refreshCallAudioBusy()

        activeFetchJob = scope.launch {
            try {
                if (useLocalDirectly) {
                    val targetIndo = fallbackIndonesianText.ifBlank { text }
                    val localRes = playTextWithLocalPiper(
                        rawText = targetIndo,
                        myGen = myGen,
                        inCall = inCallSnapshot
                    )
                    if (localRes.isFailure && myGen == playbackGen.get() && !isEffectiveTtsMuted(inCallSnapshot)) {
                        if (activeBundledClip == null) {
                            _isSpeaking.value = false
                            _mouthLevel.value = 0f
                        }
                        localRes.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }?.let { msg ->
                            onTtsError?.invoke(msg)
                        }
                        if (!fallbackClip.isNullOrBlank() && !isCallModeActive) {
                            playBundledAssetClip(fallbackClip)
                        }
                    }
                    return@launch
                }

                val segments: List<SpeechSegment> = if (needsTranslation &&
                    resolvedLang != TtsLanguagePreset.INDONESIAN &&
                    resolvedLang != TtsLanguagePreset.AUTO
                ) {
                    val cleaned = IndonesianTtsNormalizer.stripMarkdown(text)
                    if (cleaned.isBlank()) emptyList()
                    else listOf(SpeechSegment(translateToLanguage(cleaned, resolvedLang), resolvedLang))
                } else {
                    SseTagParser.extractSpeechSegments(text, resolvedLang)
                }

                val result = synthesizeAndQueueSegments(
                    segments = segments,
                    myGen = myGen,
                    inCall = inCallSnapshot
                )

                if (result.isFailure && myGen == playbackGen.get() && !isEffectiveTtsMuted(inCallSnapshot)) {
                    if (allowRuntimeFailover && (!inCallSnapshot || isCallModeActive)) {
                        val targetIndo = fallbackIndonesianText.ifBlank { text }
                        val piperRes = playTextWithLocalPiper(
                            rawText = targetIndo,
                            myGen = myGen,
                            inCall = inCallSnapshot
                        )
                        if (piperRes.isSuccess) {
                            return@launch
                        }
                        if (activeBundledClip == null) {
                            _isSpeaking.value = false
                            _mouthLevel.value = 0f
                        }
                        val errMsg = piperRes.exceptionOrNull()?.message
                            ?: result.exceptionOrNull()?.message
                        errMsg?.takeIf { it.isNotBlank() }?.let { onTtsError?.invoke(it) }
                        if (!fallbackClip.isNullOrBlank() && !isCallModeActive) {
                            playBundledAssetClip(fallbackClip)
                        }
                        return@launch
                    }

                    if (activeBundledClip == null) {
                        _isSpeaking.value = false
                        _mouthLevel.value = 0f
                    }
                    result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }?.let { msg ->
                        onTtsError?.invoke(msg)
                    }
                    if (!fallbackClip.isNullOrBlank() && !isCallModeActive) {
                        playBundledAssetClip(fallbackClip)
                    }
                }
            } finally {
                if (myGen == playbackGen.get()) {
                    isCallTtsFetching = false
                    activeFetchJob = null
                    refreshCallAudioBusy()
                }
            }
        }
    }

    private fun resolveReadyLocalPiperStatus(): Result<Pair<LocalPiperModelStatus, File>> {
        val status = localPiperStore.readStatus()
        val modelDirPath = status.modelDirPath
        if (!status.isInstalled || modelDirPath == null) {
            return Result.failure(IllegalStateException("Model Piper lokal belum terpasang."))
        }
        val quarantineReason = localPiperStore.consumeCrashLoopIfPending(modelDirPath)
        if (quarantineReason != null) {
            return Result.failure(IllegalStateException(quarantineReason))
        }
        return Result.success(status to File(modelDirPath))
    }

    private suspend fun playTextWithLocalPiper(
        rawText: String,
        myGen: Int,
        inCall: Boolean
    ): Result<Unit> {
        val (status, modelDir) = resolveReadyLocalPiperStatus().getOrElse { return Result.failure(it) }
        val chunks = prepareLocalPiperChunks(
            rawText = rawText,
            hasEnglishModel = status.hasEnglishModel
        )
        if (chunks.isEmpty()) {
            return Result.failure(IllegalStateException("Teks TTS kosong."))
        }

        withContext(Dispatchers.Main.immediate) {
            activeBundledClip = null
            releaseFallbackPlayer()
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            updateExoActiveSnapshot()
        }

        return coroutineScope {
            val audioQueue = Channel<LocalPiperAudio>(capacity = 4)
            val anyProduced = AtomicBoolean(false)
            val firstError = AtomicReference<Throwable?>(null)

            val producer = launch(Dispatchers.IO) {
                try {
                    for (chunk in chunks) {
                        if (isEffectiveTtsMuted(inCall) || myGen != playbackGen.get() || (inCall && !isCallModeActive)) break
                        val res = localPiperEngine.synthesize(
                            cleanText = chunk.text,
                            modelDir = modelDir,
                            languageCode = chunk.languageCode
                        )
                        val audio = res.getOrNull()
                        if (audio != null) {
                            if (!isEffectiveTtsMuted(inCall) && myGen == playbackGen.get() && (!inCall || isCallModeActive)) {
                                anyProduced.set(true)
                                audioQueue.send(audio)
                            }
                        } else {
                            firstError.compareAndSet(null, res.exceptionOrNull())
                            if (!anyProduced.get()) break
                        }
                    }
                } finally {
                    audioQueue.close()
                }
            }

            playAudioQueueWithTrack(myGen = myGen, inCall = inCall, queue = audioQueue)
            audioQueue.cancel()
            producer.join()
            scheduleIdleUnload()

            if (myGen == playbackGen.get() && activeBundledClip == null) {
                _isSpeaking.value = false
                _mouthLevel.value = 0f
                refreshCallAudioBusy()
            }

            if (anyProduced.get()) {
                Result.success(Unit)
            } else {
                Result.failure(firstError.get() ?: IllegalStateException("Gagal menyintesis suara Piper Lokal."))
            }
        }
    }

    private suspend fun streamChannelWithLocalPiper(
        myGen: Int,
        inCall: Boolean,
        initialBatch: String?,
        channel: Channel<String>
    ): Result<Unit> {
        val (status, modelDir) = resolveReadyLocalPiperStatus().getOrElse { return Result.failure(it) }

        withContext(Dispatchers.Main.immediate) {
            activeBundledClip = null
            releaseFallbackPlayer()
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            updateExoActiveSnapshot()
        }

        return coroutineScope {
            val audioQueue = Channel<LocalPiperAudio>(capacity = 4)
            val anyProduced = AtomicBoolean(false)
            val firstError = AtomicReference<Throwable?>(null)

            val producer = launch(Dispatchers.IO) {
                try {
                    suspend fun processRawBatch(rawBatch: String) {
                        val subChunks = prepareLocalPiperChunks(
                            rawText = rawBatch,
                            hasEnglishModel = status.hasEnglishModel
                        )
                        for (sub in subChunks) {
                            if (isEffectiveTtsMuted(inCall) || myGen != playbackGen.get() || (inCall && !isCallModeActive)) break
                            localPiperEngine.synthesize(
                                cleanText = sub.text,
                                modelDir = modelDir,
                                languageCode = sub.languageCode
                            )
                                .onSuccess { audio ->
                                    if (!isEffectiveTtsMuted(inCall) && myGen == playbackGen.get() && (!inCall || isCallModeActive)) {
                                        anyProduced.set(true)
                                        audioQueue.send(audio)
                                    }
                                }
                                .onFailure { err ->
                                    firstError.compareAndSet(null, err)
                                }
                        }
                    }

                    if (!initialBatch.isNullOrBlank()) {
                        processRawBatch(initialBatch)
                    }

                    for (firstSentence in channel) {
                        if (isEffectiveTtsMuted(inCall) || myGen != playbackGen.get() || (inCall && !isCallModeActive)) break
                        val batchBuilder = StringBuilder(firstSentence.trim())
                        while (batchBuilder.length < 420) {
                            val extra = channel.tryReceive().getOrNull()?.trim() ?: break
                            if (extra.isNotBlank()) {
                                if (batchBuilder.isNotEmpty()) batchBuilder.append(' ')
                                batchBuilder.append(extra)
                            }
                        }
                        processRawBatch(batchBuilder.toString())
                    }
                } finally {
                    audioQueue.close()
                }
            }

            playAudioQueueWithTrack(myGen = myGen, inCall = inCall, queue = audioQueue)
            audioQueue.cancel()
            producer.join()
            scheduleIdleUnload()

            if (myGen == playbackGen.get() && activeBundledClip == null) {
                _isSpeaking.value = false
                _mouthLevel.value = 0f
                refreshCallAudioBusy()
            }

            if (anyProduced.get()) {
                Result.success(Unit)
            } else {
                Result.failure(firstError.get() ?: IllegalStateException("Gagal menyintesis suara Piper Lokal."))
            }
        }
    }

    private suspend fun playAudioQueueWithTrack(
        myGen: Int,
        inCall: Boolean,
        queue: Channel<LocalPiperAudio>,
        ignoreMute: Boolean = false
    ) = withContext(Dispatchers.IO) {
        var track: AudioTrack? = null
        var currentRate = 0
        var totalFramesWritten = 0L
        var smoothedLevel = 0.0
        var interrupted = false
        var trackRecreations = 0
        var zeroWrites = 0
        var playbackError: String? = null

        fun shouldAbort(): Boolean =
            !coroutineContext.isActive ||
                myGen != playbackGen.get() ||
                (!ignoreMute && isEffectiveTtsMuted(inCall)) ||
                (inCall && !isCallModeActive)

        try {
            for (audio in queue) {
                if (shouldAbort()) {
                    interrupted = true
                    break
                }
                if (audio.samples.isEmpty()) continue
                if (audio.spokenText.isNotBlank()) {
                    recordSpokenChunk(myGen, audio.spokenText)
                }

                if (track == null || currentRate != audio.sampleRate) {
                    val oldTrack = track
                    if (oldTrack != null) {
                        drainAndReleaseTrack(
                            track = oldTrack,
                            sampleRate = currentRate,
                            totalFramesWritten = totalFramesWritten,
                            myGen = myGen,
                            inCall = inCall,
                            ignoreMute = ignoreMute
                        )
                    }
                    currentRate = audio.sampleRate
                    totalFramesWritten = 0L
                    val newTrack = createPcm16Track(sampleRate = currentRate, inCall = inCall)
                    track = newTrack
                    synchronized(audioTrackLock) {
                        activeAudioTrack = newTrack
                    }
                    newTrack.play()
                }

                isLocalTrackPlaying = true
                _isSpeaking.value = true
                refreshCallAudioBusy()

                val samples = audio.samples
                val shortSamples = ShortArray(samples.size) { i ->
                    (samples[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                }
                var offset = 0
                val sliceFloats = LOCAL_PIPER_SLICE_FLOATS
                while (offset < shortSamples.size) {
                    if (shouldAbort()) {
                        interrupted = true
                        break
                    }
                    val count = minOf(sliceFloats, shortSamples.size - offset)
                    val (mouth, nextSmooth) = LocalPiperAudioHelpers.computeSliceMouthLevel(
                        samples = samples,
                        offset = offset,
                        count = count,
                        prevSmoothed = smoothedLevel
                    )
                    smoothedLevel = nextSmooth
                    val prevMouth = _mouthLevel.value
                    if ((mouth == 0f && prevMouth != 0f) || abs(mouth - prevMouth) >= 0.02f) {
                        _mouthLevel.value = mouth
                    }

                    val currentTrack = track ?: break
                    val written = currentTrack.write(shortSamples, offset, count)
                    if (written < 0) {
                        if (shouldAbort()) {
                            // Dihentikan sengaja (stop/mute/ganti generasi), bukan kegagalan.
                            interrupted = true
                            break
                        }
                        Log.w(TAG, "AudioTrack.write gagal: kode=$written (percobaan pulih ke-${trackRecreations + 1})")
                        if (LocalPiperAudioHelpers.isRecoverableTrackWriteError(written) &&
                            trackRecreations < LOCAL_PIPER_MAX_TRACK_RECREATIONS
                        ) {
                            trackRecreations++
                            stopAndReleaseTrack(currentTrack)
                            val recreated = createPcm16Track(sampleRate = currentRate, inCall = inCall)
                            track = recreated
                            synchronized(audioTrackLock) {
                                activeAudioTrack = recreated
                            }
                            totalFramesWritten = 0L
                            recreated.play()
                            continue
                        }
                        playbackError = "Gagal memutar suara Piper Lokal (kode AudioTrack $written)."
                        interrupted = true
                        break
                    }
                    if (written == 0) {
                        zeroWrites++
                        if (zeroWrites > LOCAL_PIPER_MAX_ZERO_WRITES) {
                            playbackError = "Gagal memutar suara Piper Lokal (AudioTrack tidak menerima data)."
                            interrupted = true
                            break
                        }
                        delay(LOCAL_PIPER_ZERO_WRITE_BACKOFF_MS)
                        continue
                    }
                    zeroWrites = 0
                    offset += written
                    totalFramesWritten += written.toLong()
                }
                if (interrupted) break
            }
        } catch (t: Throwable) {
            interrupted = true
            if (t !is CancellationException) {
                playbackError = "Gagal memutar suara Piper Lokal: ${t.message ?: t.javaClass.simpleName}"
            }
            Log.e(TAG, "AudioTrack Piper playback error", t)
        } finally {
            if (!interrupted && !shouldAbort() && track != null && totalFramesWritten > 0L) {
                drainAndReleaseTrack(
                    track = track,
                    sampleRate = currentRate,
                    totalFramesWritten = totalFramesWritten,
                    myGen = myGen,
                    inCall = inCall,
                    ignoreMute = ignoreMute
                )
            } else {
                stopAndReleaseTrack(track)
            }
            isLocalTrackPlaying = false
            synchronized(audioTrackLock) {
                if (activeAudioTrack === track) {
                    activeAudioTrack = null
                }
            }
            if (myGen == playbackGen.get() && activeBundledClip == null) {
                _mouthLevel.value = 0f
                _isSpeaking.value = false
                refreshCallAudioBusy()
            }
            val errorToReport = playbackError
            if (errorToReport != null && myGen == playbackGen.get()) {
                scope.launch { onTtsError?.invoke(errorToReport) }
            }
        }
    }

    private suspend fun drainAndReleaseTrack(
        track: AudioTrack,
        sampleRate: Int,
        totalFramesWritten: Long,
        myGen: Int,
        inCall: Boolean,
        ignoreMute: Boolean
    ) {
        val silenceFrames = if (sampleRate > 0) {
            ((sampleRate.toLong() * 45L) / 1_000L).toInt().coerceIn(0, 4096)
        } else {
            0
        }
        val writtenSilence = if (silenceFrames > 0) {
            val zeros = ShortArray(silenceFrames)
            runCatching { track.write(zeros, 0, zeros.size) }
                .getOrDefault(0)
                .coerceAtLeast(0)
                .toLong()
        } else {
            0L
        }
        val expectedFrames = totalFramesWritten + writtenSilence

        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
        }
        var waitedMs = 0L
        while (coroutineContext.isActive &&
            myGen == playbackGen.get() &&
            (ignoreMute || !isEffectiveTtsMuted(inCall)) &&
            (!inCall || isCallModeActive) &&
            waitedMs < 1200L
        ) {
            val head = runCatching { track.playbackHeadPosition.toLong() and 0xFFFF_FFFFL }
                .getOrDefault(expectedFrames)
            if (head >= expectedFrames) break
            delay(25L)
            waitedMs += 25L
        }
        val aborted = !coroutineContext.isActive ||
            myGen != playbackGen.get() ||
            (!ignoreMute && isEffectiveTtsMuted(inCall)) ||
            (inCall && !isCallModeActive)
        if (aborted) {
            runCatching {
                track.pause()
                track.flush()
            }
        }
        runCatching { track.release() }
    }

    private fun createPcm16Track(sampleRate: Int, inCall: Boolean): AudioTrack {
        val useCommunication = inCall && callAudioRouter.requiresCommunicationUsage.value
        val usage = if (useCommunication) {
            PlatformAudioAttributes.USAGE_VOICE_COMMUNICATION
        } else {
            PlatformAudioAttributes.USAGE_MEDIA
        }
        val minBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        val bufferBytes = maxOf(minBytes, 4096 * 2)
        val attrs = PlatformAudioAttributes.Builder()
            .setContentType(PlatformAudioAttributes.CONTENT_TYPE_SPEECH)
            .setUsage(usage)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setSampleRate(sampleRate)
            .build()
        return AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun stopAndReleaseTrack(track: AudioTrack?) {
        if (track == null) return
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.pause()
            }
            track.flush()
            track.stop()
        }
        runCatching { track.release() }
    }

    private fun interruptActiveAudioTrack() {
        val track = synchronized(audioTrackLock) { activeAudioTrack }
        if (track != null) {
            runCatching {
                track.pause()
                track.flush()
                track.stop()
            }
        }
        isLocalTrackPlaying = false
    }

    private suspend fun synthesizeAndQueueSegments(
        segments: List<SpeechSegment>,
        myGen: Int,
        inCall: Boolean
    ): Result<Unit> {
        if (segments.isEmpty()) {
            return Result.failure(IllegalStateException("Teks TTS kosong."))
        }
        val requests = buildList {
            for (seg in segments) {
                val normalized = IndonesianTtsNormalizer.normalizeForLanguage(seg.text, seg.languageCode)
                if (!hasSpeakableContent(normalized)) continue
                val chunks = SseTagParser.splitForTts(normalized, minLen = 28, maxChunks = 16, maxTotalChars = 4000)
                for (chunk in chunks) {
                    if (hasSpeakableContent(chunk)) {
                        add(CloudTtsChunkRequest(text = chunk, languageCode = seg.languageCode))
                    }
                }
            }
        }
        if (requests.isEmpty()) {
            return Result.failure(IllegalStateException("Teks TTS kosong."))
        }

        fun isAborted(): Boolean =
            isEffectiveTtsMuted(inCall) || myGen != playbackGen.get() || (inCall && !isCallModeActive)

        val pipelineRes = CloudTtsPipeline.execute(
            isAborted = ::isAborted,
            produceRequests = { emit ->
                for (req in requests) {
                    if (isAborted()) break
                    emit(req)
                }
            },
            synthesize = { req -> synthesizeWithFailover(req.text, req.languageCode) },
            onChunkReady = { chunkIdx, req, payload ->
                if (isAborted()) {
                    false
                } else {
                    enqueueInMemoryAudioChunk(
                        gen = myGen,
                        chunkIndex = chunkIdx,
                        bytes = payload.bytes,
                        ext = payload.extension,
                        replacePlaylist = chunkIdx == 0,
                        spokenText = req.text
                    )
                    true
                }
            }
        )

        return if (pipelineRes.anyQueued) {
            Result.success(Unit)
        } else {
            Result.failure(pipelineRes.lastError ?: IllegalStateException("Gagal memutar suara Cloud TTS."))
        }
    }

    private suspend fun synthesizeWithFailover(
        text: String,
        languageCode: String
    ): Result<TtsAudioPayload> {
        val candidates = resolveConfiguredCandidates()
        if (candidates.isEmpty()) {
            return Result.failure(IllegalStateException("Belum ada provider Cloud TTS yang dikonfigurasi."))
        }
        var lastFailure: Throwable = IllegalStateException("Sintesis Cloud TTS gagal.")
        for ((provider, config) in candidates) {
            val effectiveLang = TtsLanguagePreset.normalizeCode(languageCode, fallback = config.languageCode)
            val res = provider.synthesize(
                httpClient = ttsHttpClient,
                request = TtsSynthesisRequest(
                    text = text,
                    languageCode = effectiveLang,
                    config = config
                )
            )
            if (res.isSuccess) return res
            res.exceptionOrNull()?.let { err ->
                lastFailure = err
                Log.w(TAG, "${provider.spec.displayName} failed: ${err.message}")
            }
        }
        return Result.failure(lastFailure)
    }

    private suspend fun translateToLanguage(text: String, targetLang: String): String {
        val langInstruction = when (targetLang) {
            TtsLanguagePreset.JAPANESE ->
                "Terjemahkan teks Indonesia ke bahasa Jepang natural gaya sopan, memanggil lawan bicara \"ご主人様\". Output HANYA terjemahan Jepang, tanpa romaji, tanpa penjelasan."
            TtsLanguagePreset.ENGLISH ->
                "Translate the Indonesian text into natural, warm, polite spoken English. Output ONLY the English translation without markdown or explanations."
            else ->
                "Translate the Indonesian text into natural spoken language code '$targetLang'. Output ONLY the translation without markdown or explanations."
        }
        val res = DirectLlmClient.complete(
            httpClient = httpClient,
            messages = listOf(
                ChatTurnDto(role = "system", content = langInstruction),
                ChatTurnDto(role = "user", content = text)
            ),
            temperature = 0.3,
            maxTokens = 800
        )
        return res.getOrNull()?.takeIf { it.isNotBlank() } ?: text
    }

    fun playBundledAssetClip(filename: String) {
        if (isEffectiveClipMuted() || isCallModeActive || filename.isBlank()) return
        scope.launch {
            val isTtsActive = (_isSpeaking.value && activeBundledClip == null) ||
                (!isEffectiveTtsMuted(inCall = false) && (activeFetchJob?.isActive == true || callStreamJob?.isActive == true))
            if (isEffectiveClipMuted() || isCallModeActive || isTtsActive) return@launch
            releaseFallbackPlayer()
            activeBundledClip = filename
            runCatching {
                exoPlayer.setPlaybackParameters(PlaybackParameters.DEFAULT)
                val assetUri = Uri.parse("file:///android_asset/live2d/characters/rem/audio/$filename")
                exoPlayer.setMediaItem(MediaItem.fromUri(assetUri))
                exoPlayer.prepare()
                exoPlayer.play()
            }.onFailure { err ->
                Log.e(TAG, "ExoPlayer asset play failed, falling back to MediaPlayer", err)
                activeBundledClip = null
                playAssetViaMediaPlayer(filename)
            }
        }
    }

    private fun stopTtsImmediateInternal() {
        val nextGen = playbackGen.incrementAndGet()
        inMemoryWavRegistry.evictOlderThan(nextGen)
        activeFetchJob?.cancel()
        activeFetchJob = null
        isCallStreamFeeding = false
        isCallTtsFetching = false
        callSentenceChannel?.close()
        callSentenceChannel = null
        callStreamJob?.cancel()
        callStreamJob = null
        interruptActiveAudioTrack()
        if (activeBundledClip == null) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            updateExoActiveSnapshot()
            _isSpeaking.value = false
            _mouthLevel.value = 0f
        }
        refreshCallAudioBusy()
    }

    fun stopTts() {
        scope.launch {
            stopTtsImmediateInternal()
        }
    }

    fun stopClip() {
        scope.launch {
            releaseFallbackPlayer()
            if (activeBundledClip != null) {
                activeBundledClip = null
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                updateExoActiveSnapshot()
                _isSpeaking.value = false
                _mouthLevel.value = 0f
                refreshCallAudioBusy()
            }
        }
    }

    private fun playAssetViaMediaPlayer(filename: String) {
        if (isClipMuted || isCallModeActive) return
        runCatching {
            releaseFallbackPlayer()
            val afd = appContext.assets.openFd("live2d/characters/rem/audio/$filename")
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    PlatformAudioAttributes.Builder()
                        .setContentType(PlatformAudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                setOnPreparedListener {
                    _isSpeaking.value = true
                    start()
                }
                setOnCompletionListener {
                    _isSpeaking.value = false
                    _mouthLevel.value = 0f
                    releaseFallbackPlayer()
                }
                setOnErrorListener { _, _, _ ->
                    _isSpeaking.value = false
                    _mouthLevel.value = 0f
                    releaseFallbackPlayer()
                    true
                }
                prepareAsync()
            }
            fallbackPlayer = mp
        }.onFailure { err ->
            Log.e(TAG, "MediaPlayer asset fallback failed for $filename", err)
            _isSpeaking.value = false
            _mouthLevel.value = 0f
        }
    }

    private fun releaseFallbackPlayer() {
        fallbackPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        fallbackPlayer = null
    }

    private fun stopImmediateInternal() {
        activeBundledClip = null
        releaseFallbackPlayer()
        stopTtsImmediateInternal()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        updateExoActiveSnapshot()
        _isSpeaking.value = false
        _mouthLevel.value = 0f
        _isCallAudioBusy.value = false
    }

    fun stop() {
        scope.launch {
            stopImmediateInternal()
        }
    }

    fun release() {
        isCallModeActive = false
        prewarmJob?.cancel()
        prewarmJob = null
        idleUnloadJob?.cancel()
        idleUnloadJob = null
        runCatching { appContext.unregisterComponentCallbacks(memoryCallbacks) }
        callAudioRouter.exitCallMode()
        val engineToClose = if (engineReleased) null else LocalPiperEngineHolder.release()
        engineReleased = true
        scope.launch {
            stopImmediateInternal()
            // Engine dipakai bersama; hanya pemakai terakhir yang benar-benar menutupnya.
            engineToClose?.close()
            inMemoryWavRegistry.clear()
            exoPlayer.release()
        }
    }

    companion object {
        private const val TAG = "TtsAudioManager"
        private const val LOCAL_PIPER_SLICE_FLOATS = 512

        // Piper berjalan lokal (tanpa biaya API), jadi batas teks dibuat longgar agar kalimat
        // panjang tidak terpotong diam-diam dan sisa chunk tidak digabung jadi satu chunk raksasa.
        private const val LOCAL_PIPER_MAX_CHUNKS = 400
        private const val LOCAL_PIPER_MAX_TOTAL_CHARS = 20_000

        private const val LOCAL_PIPER_MAX_TRACK_RECREATIONS = 2
        private const val LOCAL_PIPER_MAX_ZERO_WRITES = 50
        private const val LOCAL_PIPER_ZERO_WRITE_BACKOFF_MS = 5L

        private const val LOCAL_PIPER_IDLE_UNLOAD_MS = 10L * 60L * 1000L
        private const val TRIM_UNLOAD_MIN_IDLE_MS = 15_000L
        private const val LOCAL_PIPER_MIN_ALNUM_CHARS = 3

        private val QUOTED_ENGLISH_SPAN_REGEX = Regex(
            """["“]([^"”\r\n]{3,})["”]|(?<=^|[\s(:])'([^'\r\n]{3,})'(?=$|[\s).,!?:;])"""
        )
        private val SENTENCE_BOUNDARY_SPLIT_REGEX = Regex("""(?<=[.!?])\s+|\n+""")
        private val WORD_TOKEN_REGEX = Regex("""[A-Za-z]+(?:'[A-Za-z]+)?""")
        private val ENGLISH_DIGRAPH_REGEX = Regex("""th|sh|ch|wh|qu|oo|ee|ea|ck|ght|tion|ment|ness|able|ing\b|ed\b|ly\b""")

        private val INDONESIAN_MARKERS = setOf(
            "aku", "kamu", "saya", "kita", "kami", "mereka", "dia", "kalian", "tuan", "nona",
            "yang", "dan", "atau", "di", "ke", "dari", "untuk", "buat", "dengan", "tanpa",
            "pada", "dalam", "tentang", "oleh", "sebagai", "karena", "sebab", "kalau", "jika",
            "bila", "tapi", "tetapi", "namun", "padahal", "sedangkan", "jadi", "maka", "lalu",
            "kemudian", "adalah", "ialah", "merupakan", "ada", "tidak", "tak", "bukan",
            "jangan", "belum", "sudah", "udah", "telah", "akan", "mau", "ingin", "sedang",
            "lagi", "masih", "pernah", "bisa", "dapat", "boleh", "harus", "wajib", "perlu",
            "butuh", "suka", "cinta", "sayang", "tahu", "tau", "paham", "mengerti", "pikir",
            "rasa", "lihat", "dengar", "bilang", "kata", "tanya", "jawab", "coba", "ambil",
            "kasih", "beri", "simpan", "catat", "hapus", "ubah", "ganti", "cari", "cek",
            "atur", "buka", "tutup", "mulai", "selesai", "lanjut", "berhenti", "makan",
            "minum", "tidur", "kerja", "jalan", "pulang", "datang", "pergi", "masuk", "keluar",
            "hari", "ini", "itu", "sini", "situ", "sana", "besok", "kemarin", "sekarang",
            "nanti", "tadi", "dulu", "baru", "lama", "cepat", "lambat", "banyak", "sedikit",
            "semua", "setiap", "beberapa", "lebih", "paling", "sangat", "banget", "sekali",
            "aja", "saja", "juga", "pun", "kok", "sih", "nih", "dong", "deh", "ya", "yah",
            "iya", "enggak", "nggak", "gak", "ga", "apa", "siapa", "mana", "kapan", "kenapa",
            "mengapa", "bagaimana", "gimana", "berapa", "halo", "hai", "selamat", "pagi",
            "siang", "sore", "malam", "terima", "maaf", "tolong", "silakan", "baik", "bagus",
            "jelek", "enak", "susah", "mudah", "gampang", "sulit", "uang", "rupiah", "saldo",
            "jurnal", "catatan", "jadwal", "pengingat", "tentu", "memang", "mungkin", "pasti",
            "hanya", "cuma", "bahkan", "sampai", "hingga", "antara", "sekitar", "setelah",
            "sebelum", "saat", "waktu", "ketika", "selama", "seperti", "kayak", "biar",
            "supaya", "agar", "rapat", "harga"
        )

        private val ENGLISH_STRONG_MARKERS = setOf(
            "the", "an", "is", "are", "am", "was", "were", "be", "been", "being",
            "have", "has", "had", "do", "does", "did", "will", "would", "can", "could",
            "should", "shall", "may", "might", "must", "this", "that", "these", "those",
            "you", "your", "yours", "we", "our", "ours", "they", "their", "theirs",
            "he", "his", "him", "she", "her", "hers", "it", "its", "me", "us", "them",
            "my", "mine", "what", "when", "where", "why", "how", "who", "whom", "whose",
            "which", "with", "for", "from", "into", "about", "through", "between", "under",
            "over", "after", "before", "while", "until", "unless", "because", "although",
            "though", "however", "actually", "basically", "honestly", "really", "very",
            "just", "only", "also", "still", "already", "never", "always", "often",
            "sometimes", "here", "there", "please", "thank", "thanks", "sorry", "excuse",
            "hello", "hey", "good", "morning", "afternoon", "evening", "night", "welcome",
            "sure", "alright", "let", "lets", "let's", "don't", "doesn't", "didn't",
            "won't", "can't", "couldn't", "shouldn't", "wouldn't", "isn't", "aren't",
            "wasn't", "weren't", "haven't", "hasn't", "hadn't", "i'm", "you're", "we're",
            "they're", "he's", "she's", "it's", "that's", "there's", "here's", "what's",
            "i've", "you've", "we've", "they've", "i'll", "you'll", "we'll", "they'll",
            "i'd", "you'd", "we'd", "and", "but", "not", "or", "to", "of", "in", "on",
            "at", "pass", "salt", "feeling", "today", "tomorrow", "yesterday",
            "appreciate", "offer", "course", "problem", "understand", "mean", "means",
            "say", "said", "tell", "told", "ask", "asked", "need", "want", "like", "love",
            "know", "think", "believe", "remember", "forget", "try", "make", "made",
            "take", "took", "give", "gave", "get", "got", "go", "went", "gone", "come",
            "came", "see", "saw", "seen", "look", "listen", "hear", "heard", "speak",
            "spoke", "talk", "read", "write", "wrote", "help", "check", "find", "found",
            "keep", "kept", "leave", "left", "start", "stop", "ready", "time", "day",
            "week", "year", "people", "person", "friend", "friends", "work", "home",
            "life", "world", "something", "anything", "everything", "nothing", "someone",
            "anyone", "everyone", "anytime", "practice"
        )

        internal fun isLikelyEnglishQuote(inner: String): Boolean {
            val words = WORD_TOKEN_REGEX.findAll(inner)
                .map { it.value.lowercase(Locale.ROOT) }
                .toList()
            if (words.size < 2) return false
            if (words.any { it in INDONESIAN_MARKERS }) return false
            val strongCount = words.count { it in ENGLISH_STRONG_MARKERS || it == "i" }
            if (words.size == 2) return strongCount == 2
            val hasApostropheOrDigraph = words.any { '\'' in it || ENGLISH_DIGRAPH_REGEX.containsMatchIn(it) }
            return strongCount >= 2 || (strongCount >= 1 && hasApostropheOrDigraph)
        }

        internal fun isLikelyEnglishSentence(sentence: String): Boolean {
            val words = WORD_TOKEN_REGEX.findAll(sentence)
                .map { it.value.lowercase(Locale.ROOT) }
                .toList()
            if (words.size < 2) return false
            if (words.any { it in INDONESIAN_MARKERS }) return false
            val strongCount = words.count { it in ENGLISH_STRONG_MARKERS || it == "i" }
            if (words.size == 2) return strongCount == 2
            val hasApostropheOrDigraph = words.any { '\'' in it || ENGLISH_DIGRAPH_REGEX.containsMatchIn(it) }
            return strongCount >= 2 || (strongCount >= 1 && words.count { it.length >= 3 } >= 2 && hasApostropheOrDigraph)
        }

        internal fun splitUntaggedEnglishSpans(segments: List<SpeechSegment>): List<SpeechSegment> {
            if (segments.isEmpty()) return emptyList()
            val rawOut = mutableListOf<SpeechSegment>()

            fun appendSentenceSplit(text: String) {
                val trimmed = text.trim()
                if (!hasSpeakableContent(trimmed)) return
                val sentences = SENTENCE_BOUNDARY_SPLIT_REGEX.split(trimmed)
                for (sent in sentences) {
                    val piece = sent.trim()
                    if (!hasSpeakableContent(piece)) continue
                    val lang = if (isLikelyEnglishSentence(piece)) {
                        TtsLanguagePreset.ENGLISH
                    } else {
                        TtsLanguagePreset.INDONESIAN
                    }
                    rawOut += SpeechSegment(text = piece, languageCode = lang)
                }
            }

            for (seg in segments) {
                if (seg.languageCode != TtsLanguagePreset.INDONESIAN) {
                    rawOut += seg
                    continue
                }
                val text = seg.text
                var cursor = 0
                for (match in QUOTED_ENGLISH_SPAN_REGEX.findAll(text)) {
                    val inner = match.groupValues[1].ifEmpty { match.groupValues[2] }.trim()
                    if (!isLikelyEnglishQuote(inner)) continue
                    if (match.range.first > cursor) {
                        appendSentenceSplit(text.substring(cursor, match.range.first))
                    }
                    rawOut += SpeechSegment(text = inner, languageCode = TtsLanguagePreset.ENGLISH)
                    cursor = match.range.last + 1
                }
                if (cursor < text.length) {
                    appendSentenceSplit(text.substring(cursor))
                }
            }

            val merged = mutableListOf<SpeechSegment>()
            for (seg in rawOut) {
                if (!hasSpeakableContent(seg.text)) continue
                val prev = merged.lastOrNull()
                if (prev != null && prev.languageCode == seg.languageCode) {
                    merged[merged.lastIndex] = prev.copy(text = "${prev.text} ${seg.text}".trim())
                } else {
                    merged += seg
                }
            }
            return merged
        }

        internal fun prepareLocalPiperSegments(
            rawText: String,
            hasEnglishModel: Boolean
        ): List<SpeechSegment> {
            val extracted = SseTagParser.extractSpeechSegments(
                raw = rawText,
                defaultLanguage = TtsLanguagePreset.INDONESIAN
            ).ifEmpty {
                val plain = SseTagParser.extractPlainSpeechText(rawText).ifBlank { rawText }.trim()
                if (hasSpeakableContent(plain)) {
                    listOf(SpeechSegment(text = plain, languageCode = TtsLanguagePreset.INDONESIAN))
                } else {
                    emptyList()
                }
            }
            if (extracted.isEmpty()) return emptyList()
            return if (hasEnglishModel) splitUntaggedEnglishSpans(extracted) else extracted
        }

        internal fun prepareLocalPiperChunks(
            rawText: String,
            hasEnglishModel: Boolean
        ): List<PiperChunkRequest> {
            val segments = prepareLocalPiperSegments(rawText, hasEnglishModel)
            if (segments.isEmpty()) return emptyList()
            val out = mutableListOf<PiperChunkRequest>()
            for (seg in segments) {
                val normalized = IndonesianTtsNormalizer.normalizeForLanguage(
                    raw = seg.text,
                    languageCode = seg.languageCode,
                    applyForeignPronunciation = true
                )
                if (!hasSpeakableContent(normalized)) continue
                val rawChunks = SseTagParser.splitForTts(
                    text = normalized,
                    minLen = 28,
                    maxChunks = LOCAL_PIPER_MAX_CHUNKS,
                    maxTotalChars = LOCAL_PIPER_MAX_TOTAL_CHARS
                )
                val subChunks = mergeAndFilterPiperChunks(rawChunks)
                val targetModelLang = if (hasEnglishModel && seg.languageCode == TtsLanguagePreset.ENGLISH) {
                    TtsLanguagePreset.ENGLISH
                } else {
                    TtsLanguagePreset.INDONESIAN
                }
                for (sub in subChunks) {
                    out += PiperChunkRequest(text = sub, languageCode = targetModelLang)
                }
            }
            return out
        }

        internal fun mergeAndFilterPiperChunks(
            rawChunks: List<String>,
            minAlnumChars: Int = LOCAL_PIPER_MIN_ALNUM_CHARS
        ): List<String> {
            val speakable = rawChunks.map { it.trim() }.filter { hasSpeakableContent(it) }
            if (speakable.isEmpty()) return emptyList()
            val merged = mutableListOf<String>()
            var pendingPrefix = ""
            for (chunk in speakable) {
                val combined = if (pendingPrefix.isNotEmpty()) "$pendingPrefix $chunk" else chunk
                pendingPrefix = ""
                val alnumCount = combined.count { it.isLetterOrDigit() }
                if (alnumCount < minAlnumChars) {
                    if (merged.isNotEmpty()) {
                        merged[merged.lastIndex] = "${merged.last()} $combined"
                    } else {
                        pendingPrefix = combined
                    }
                } else {
                    merged += combined
                }
            }
            if (pendingPrefix.isNotEmpty() && merged.isNotEmpty()) {
                merged[merged.lastIndex] = "${merged.last()} $pendingPrefix"
            }
            return merged.filter { it.count { ch -> ch.isLetterOrDigit() } >= minAlnumChars }
        }

        internal fun computeCallAudioBusy(
            isStreamFeeding: Boolean,
            isFetching: Boolean,
            isExoActive: Boolean,
            isLocalTrackActive: Boolean = false
        ): Boolean = isStreamFeeding || isFetching || isExoActive || isLocalTrackActive

        internal fun shouldUseLocalPiperPrimary(
            mode: TtsEngineMode,
            hasCloudCandidates: Boolean,
            isLocalInstalled: Boolean
        ): Boolean {
            if (!isLocalInstalled) return false
            return when (mode) {
                TtsEngineMode.LOCAL_PIPER -> true
                TtsEngineMode.AUTO -> !hasCloudCandidates
                else -> false
            }
        }

        internal fun shouldPrewarmLocalPiper(
            mode: TtsEngineMode,
            isLocalInstalled: Boolean
        ): Boolean = isLocalInstalled && (mode == TtsEngineMode.LOCAL_PIPER || mode == TtsEngineMode.AUTO)

        internal fun shouldSuppressChatAudio(
            isMuted: Boolean,
            isChatSuppressed: Boolean,
            inCall: Boolean
        ): Boolean = isMuted || (isChatSuppressed && !inCall)

        internal fun hasSpeakableContent(text: String): Boolean =
            text.any { it.isLetterOrDigit() }

        fun formatErrorBanner(rawMessage: String): String {
            val clean = rawMessage.trim()
            if (clean.isEmpty()) return "Gagal menyintesis suara TTS."
            if (clean.contains("stream was reset", ignoreCase = true) ||
                clean.contains("INTERNAL_ERROR", ignoreCase = true) ||
                clean.contains("unexpected end of stream", ignoreCase = true)
            ) {
                return "Gagal suara TTS: Koneksi ke server suara terputus sementara ($clean)"
            }
            return if (clean.startsWith("Gagal", ignoreCase = true) ||
                clean.contains("belum", ignoreCase = true)
            ) {
                clean
            } else {
                "Gagal suara TTS: $clean"
            }
        }

        internal fun shouldUseCommunicationStream(route: CallAudioRoute, hasA2dp: Boolean): Boolean =
            when (route) {
                CallAudioRoute.SPEAKER, CallAudioRoute.WIRED_HEADSET -> false
                CallAudioRoute.BLUETOOTH -> !hasA2dp
                CallAudioRoute.EARPIECE -> true
            }

        /**
         * Media3 [androidx.media3.exoplayer.AudioFocusManager] hanya mendukung automatic audio focus
         * untuk `USAGE_MEDIA` dan `USAGE_GAME`; `USAGE_VOICE_COMMUNICATION` wajib memakai `handleAudioFocus = false`.
         */
        internal fun resolveExoAudioConfig(
            inCall: Boolean,
            requiresCommunicationUsage: Boolean
        ): Pair<Int, Boolean> {
            val useCommunication = inCall && requiresCommunicationUsage
            val exoUsage = if (useCommunication) C.USAGE_VOICE_COMMUNICATION else C.USAGE_MEDIA
            val handleAudioFocus = !useCommunication
            return exoUsage to handleAudioFocus
        }
    }
}
