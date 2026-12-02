package com.ecosystemku.assistant.data.audio

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
import com.ecosystemku.assistant.data.local.AiConfigField
import com.ecosystemku.assistant.data.local.ApiKeyStore
import com.ecosystemku.assistant.data.network.ChatTurnDto
import com.ecosystemku.assistant.data.network.DirectLlmClient
import com.ecosystemku.assistant.data.network.SseTagParser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

@Serializable
private data class FishAudioTtsRequestDto(
    val text: String,
    val reference_id: String,
    val format: String = "mp3"
)

@OptIn(UnstableApi::class)
class TtsAudioManager(
    context: Context,
    private val httpClient: OkHttpClient
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }
    private val playbackGen = AtomicInteger(0)
    private var activeFetchJob: Job? = null
    private var activeBundledClip: String? = null
    private var fallbackPlayer: MediaPlayer? = null

    val supertonicModelManager = SupertonicModelManager(appContext)
    private val supertonicEngine = SupertonicTtsEngine(supertonicModelManager)
    private val callAudioRouter = CallAudioRouter(appContext)
    private val inMemoryWavRegistry = InMemoryWavRegistry()

    @Volatile
    private var engineMode: TtsEngineMode = TtsEngineMode.AUTO

    @Volatile
    private var isCallModeActive: Boolean = false
    @Volatile
    private var isCallStreamFeeding: Boolean = false
    @Volatile
    private var streamInCall: Boolean = false
    @Volatile
    private var streamFallbackClip: String? = null
    private var callStreamJob: Job? = null
    private var callSentenceChannel: Channel<String>? = null
    private val _isCallAudioBusy = MutableStateFlow(false)
    val isCallAudioBusy: StateFlow<Boolean> = _isCallAudioBusy.asStateFlow()

    val callAudioRoute: StateFlow<CallAudioRoute> = callAudioRouter.currentRoute

    private var androidTts: TextToSpeech? = null
    private var androidTtsInit: CompletableDeferred<Boolean>? = null
    private var androidPulseJob: Job? = null
    private val lastRangePulseAtMs = AtomicLong(0L)
    @Volatile
    private var androidLastUtteranceId: String? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _mouthLevel = MutableStateFlow(0f)
    val mouthLevel: StateFlow<Float> = _mouthLevel.asStateFlow()

    private val trimCallback = object : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
            if (isCallModeActive && level < ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
                return
            }
            if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
            ) {
                supertonicEngine.scheduleUnloadAsync()
            }
        }

        override fun onConfigurationChanged(newConfig: Configuration) = Unit

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() {
            if (!isCallModeActive) {
                supertonicEngine.scheduleUnloadAsync()
            }
        }
    }

    init {
        appContext.registerComponentCallbacks(trimCallback)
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
                            if (androidLastUtteranceId == null && !streamStillProducing) {
                                _isSpeaking.value = false
                                _mouthLevel.value = 0f
                            }
                        }
                        refreshCallAudioBusy()
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying) {
                            _isSpeaking.value = true
                        }
                        refreshCallAudioBusy()
                    }

                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        Log.e(TAG, "ExoPlayer error: ${error.errorCodeName}", error)
                        val failedClip = activeBundledClip
                        activeBundledClip = null
                        _isSpeaking.value = false
                        _mouthLevel.value = 0f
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

    private fun refreshCallAudioBusy() {
        val exoActive = (exoPlayer.playbackState == Player.STATE_READY && exoPlayer.playWhenReady) ||
            exoPlayer.playbackState == Player.STATE_BUFFERING
        _isCallAudioBusy.value = isCallStreamFeeding || exoActive || androidLastUtteranceId != null
    }

    private fun hasValidElevenLabsConfig(): Boolean =
        ApiKeyStore.isElevenLabsConfigured(appContext)

    private fun shouldUseElevenLabs(): Boolean {
        val mode = engineMode
        return (mode == TtsEngineMode.ELEVENLABS || mode == TtsEngineMode.AUTO) &&
            hasValidElevenLabsConfig()
    }

    fun getCallEngineLabel(): String = when {
        isTtsMuted -> "Suara Dibisukan"
        shouldUseElevenLabs() -> "ElevenLabs · Cloud"
        engineMode != TtsEngineMode.ANDROID_LOCAL && supertonicEngine.isModelAvailable() ->
            "Supertonic 3 · Lokal"
        else -> "Android TTS · Lokal"
    }

    fun enterCallMode(preferSpeakerWhenNoExternal: Boolean = true) {
        scope.launch {
            isCallModeActive = true
            stopImmediateInternal()
            callAudioRouter.enterCallMode(preferSpeakerWhenNoExternal)
            applyPlayerAudioUsage(inCall = true)
            val useElevenLabs = shouldUseElevenLabs()
            supertonicEngine.setKeepWarm(!useElevenLabs)
            if (!useElevenLabs && engineMode != TtsEngineMode.ANDROID_LOCAL && supertonicEngine.isModelAvailable()) {
                supertonicEngine.prewarm()
            } else {
                ensureAndroidTtsReady()
            }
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
        scope.launch {
            stopImmediateInternal()
            supertonicEngine.setKeepWarm(false)
            applyPlayerAudioUsage(inCall = false)
            callAudioRouter.exitCallMode()
        }
    }

    private fun applyPlayerAudioUsage(inCall: Boolean) {
        val useCommunication = inCall && callAudioRouter.requiresCommunicationUsage.value
        val exoUsage = if (useCommunication) C.USAGE_VOICE_COMMUNICATION else C.USAGE_MEDIA
        exoPlayer.setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .setUsage(exoUsage)
                .build(),
            true
        )
        applyAndroidTtsUsage(inCall)
    }

    private fun currentCallAndroidStream(): Int {
        return if (callAudioRouter.requiresCommunicationUsage.value) {
            AudioManager.STREAM_VOICE_CALL
        } else {
            AudioManager.STREAM_MUSIC
        }
    }

    private fun speakAndroidChunk(tts: TextToSpeech, text: String, uid: String, qMode: Int): Int {
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, uid)
            if (isCallModeActive) {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, currentCallAndroidStream())
            }
        }
        return tts.speak(text, qMode, params, uid)
    }

    fun prewarmSupertonicAsync() {
        if (isTtsMuted) return
        if (engineMode == TtsEngineMode.ANDROID_LOCAL ||
            engineMode == TtsEngineMode.CLIPS_ONLY ||
            engineMode == TtsEngineMode.FISH_AUDIO ||
            shouldUseElevenLabs()
        ) return
        if (!supertonicEngine.isModelAvailable()) return
        scope.launch {
            supertonicEngine.prewarm()
        }
    }

    fun prewarmPreferredEngineAsync() {
        if (isTtsMuted) return
        val mode = engineMode
        if (mode == TtsEngineMode.CLIPS_ONLY ||
            mode == TtsEngineMode.FISH_AUDIO ||
            shouldUseElevenLabs()
        ) return
        val hasFishKey = mode == TtsEngineMode.AUTO &&
            ApiKeyStore.getValue(AiConfigField.TTS_API_KEY, appContext).isNotBlank()
        if (hasFishKey) return

        scope.launch {
            if (mode != TtsEngineMode.ANDROID_LOCAL && supertonicEngine.isModelAvailable()) {
                supertonicEngine.prewarm()
            } else {
                ensureAndroidTtsReady()
            }
        }
    }

    private fun enqueueInMemoryAudioChunk(
        gen: Int,
        chunkIndex: Int,
        bytes: ByteArray,
        ext: String,
        playbackParams: PlaybackParameters,
        replacePlaylist: Boolean = false
    ) {
        stopAndroidTtsImmediate()
        activeBundledClip = null
        releaseFallbackPlayer()
        val memUri = inMemoryWavRegistry.register(gen, chunkIndex, bytes, ext = ext)
        val item = MediaItem.fromUri(memUri)
        if (replacePlaylist ||
            exoPlayer.playbackState == Player.STATE_IDLE ||
            exoPlayer.playbackState == Player.STATE_ENDED
        ) {
            exoPlayer.setPlaybackParameters(playbackParams)
            exoPlayer.setMediaItem(item)
            exoPlayer.prepare()
            exoPlayer.play()
        } else {
            exoPlayer.addMediaItem(item)
        }
    }

    fun startCallSpeechStream() = startSpeechStream(inCall = true)

    fun startSpeechStream(inCall: Boolean) {
        if (isTtsMuted) return
        if (inCall && !isCallModeActive) return
        if (!inCall && (engineMode == TtsEngineMode.CLIPS_ONLY || engineMode == TtsEngineMode.FISH_AUDIO)) return

        stopTtsImmediateInternal()
        cleanupStaleTtsCacheAsync()
        val myGen = playbackGen.incrementAndGet()
        val channel = Channel<String>(Channel.UNLIMITED)
        callSentenceChannel = channel
        streamInCall = inCall
        streamFallbackClip = null
        isCallStreamFeeding = inCall
        if (inCall) {
            _isCallAudioBusy.value = true
        }

        callStreamJob = scope.launch {
            var memChunkIdx = 0
            var androidChunkIdx = 0
            var androidStarted = false
            var anyAudioQueued = false
            try {
                for (firstSentence in channel) {
                    if (isTtsMuted || myGen != playbackGen.get() || (inCall && !isCallModeActive)) break
                    // Kumpulkan kalimat lain yang sudah siap di channel agar tidak dipecah per tanda titik.
                    val batchBuilder = StringBuilder(firstSentence.trim())
                    while (batchBuilder.length < 420) {
                        val extra = channel.tryReceive().getOrNull()?.trim() ?: break
                        if (extra.isNotBlank()) {
                            if (batchBuilder.isNotEmpty()) batchBuilder.append(' ')
                            batchBuilder.append(extra)
                        }
                    }
                    val normalized = IndonesianTtsNormalizer.normalize(batchBuilder.toString())
                    if (normalized.isBlank()) continue

                    val useElevenLabs = shouldUseElevenLabs()
                    val allowSupertonicFallback = engineMode != TtsEngineMode.ANDROID_LOCAL &&
                        supertonicEngine.isModelAvailable()
                    val subChunks = when {
                        useElevenLabs -> SseTagParser.splitForTts(normalized, minLen = 28, maxChunks = 16, maxTotalChars = 4000)
                        allowSupertonicFallback -> SseTagParser.splitForTts(normalized, minLen = 40, maxChunks = 16, maxTotalChars = 4000)
                        else -> SseTagParser.splitForTts(normalized, minLen = 360, maxChunks = 12, maxTotalChars = 4000)
                    }

                    for (sub in subChunks) {
                        if (isTtsMuted || myGen != playbackGen.get() || (inCall && !isCallModeActive)) break
                        var playedChunk = false
                        if (useElevenLabs) {
                            val mp3Bytes = fetchElevenLabsAudioBytes(sub)
                            if (mp3Bytes != null && !isTtsMuted && myGen == playbackGen.get() && (!inCall || isCallModeActive)) {
                                androidStarted = false
                                enqueueInMemoryAudioChunk(
                                    gen = myGen,
                                    chunkIndex = memChunkIdx++,
                                    bytes = mp3Bytes,
                                    ext = "mp3",
                                    playbackParams = PlaybackParameters.DEFAULT
                                )
                                playedChunk = true
                                anyAudioQueued = true
                            }
                        }
                        if (!playedChunk && allowSupertonicFallback && !isTtsMuted && myGen == playbackGen.get() && (!inCall || isCallModeActive)) {
                            val tuning = supertonicModelManager.getTuning()
                            val voiceName = supertonicModelManager.getSelectedVoiceFast()
                            val effectiveSteps = if (inCall) minOf(tuning.steps, 5) else tuning.steps
                            val wavBytes = supertonicEngine.synthesizeChunkToWavBytes(
                                text = sub,
                                voiceName = voiceName,
                                lang = "id",
                                totalSteps = effectiveSteps,
                                speed = tuning.speed,
                                blendVoice = tuning.blendVoice,
                                blendRatio = tuning.blendRatio
                            )
                            if (wavBytes != null && !isTtsMuted && myGen == playbackGen.get() && (!inCall || isCallModeActive)) {
                                val playbackParams = if (abs(tuning.pitch - 1.0f) < 0.005f) {
                                    PlaybackParameters.DEFAULT
                                } else {
                                    PlaybackParameters(1.0f, tuning.pitch)
                                }
                                androidStarted = false
                                enqueueInMemoryAudioChunk(
                                    gen = myGen,
                                    chunkIndex = memChunkIdx++,
                                    bytes = wavBytes,
                                    ext = "wav",
                                    playbackParams = playbackParams
                                )
                                playedChunk = true
                                anyAudioQueued = true
                            }
                        }
                        if (!playedChunk && !isTtsMuted && myGen == playbackGen.get() && (!inCall || isCallModeActive)) {
                            val ready = ensureAndroidTtsReady()
                            val tts = androidTts
                            if (ready && tts != null && !isTtsMuted && myGen == playbackGen.get()) {
                                if (!androidStarted) {
                                    activeBundledClip = null
                                    releaseFallbackPlayer()
                                    exoPlayer.stop()
                                    exoPlayer.clearMediaItems()
                                    installAndroidUtteranceListener(myGen, fallbackClip = null)
                                    androidStarted = true
                                }
                                val uid = "rem_${myGen}_${androidChunkIdx}"
                                val qMode = if (androidChunkIdx == 0) {
                                    TextToSpeech.QUEUE_FLUSH
                                } else {
                                    TextToSpeech.QUEUE_ADD
                                }
                                androidChunkIdx++
                                androidLastUtteranceId = uid
                                val rc = speakAndroidChunk(tts, sub, uid, qMode)
                                if (rc == TextToSpeech.SUCCESS) {
                                    anyAudioQueued = true
                                } else {
                                    androidLastUtteranceId = null
                                }
                            }
                        }
                    }
                }
            } finally {
                if (myGen == playbackGen.get()) {
                    isCallStreamFeeding = false
                    callSentenceChannel = null
                    callStreamJob = null
                    val exoEnded = exoPlayer.playbackState == Player.STATE_ENDED ||
                        exoPlayer.playbackState == Player.STATE_IDLE
                    if (exoEnded && androidLastUtteranceId == null && activeBundledClip == null) {
                        _isSpeaking.value = false
                        _mouthLevel.value = 0f
                    }
                    refreshCallAudioBusy()
                    val fb = streamFallbackClip
                    if (!anyAudioQueued && !inCall && !isTtsMuted && !fb.isNullOrBlank()) {
                        playBundledAssetClip(fb)
                    }
                }
            }
        }
    }

    fun enqueueCallSentence(sentence: String) = enqueueSpeechSentence(sentence)

    fun enqueueSpeechSentence(sentence: String) {
        if (isTtsMuted || sentence.isBlank()) return
        if (streamInCall && !isCallModeActive) return
        callSentenceChannel?.trySend(sentence)
    }

    fun finishCallSpeechStream(tailText: String?) = finishSpeechStream(tailText, fallbackClip = null)

    fun finishSpeechStream(tailText: String?, fallbackClip: String? = null) {
        streamFallbackClip = fallbackClip
        val ch = callSentenceChannel
        if (ch != null) {
            if (!tailText.isNullOrBlank() && !isTtsMuted && (!streamInCall || isCallModeActive)) {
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
        if (mode != TtsEngineMode.AUTO && mode != TtsEngineMode.SUPERTONIC_LOCAL && !isCallModeActive) {
            supertonicEngine.scheduleUnloadAsync()
        }
    }

    fun getSupertonicStatus(): SupertonicModelStatus = supertonicModelManager.getStatus()

    suspend fun importSupertonicZip(uri: Uri): Result<SupertonicModelStatus> {
        supertonicEngine.unload()
        return supertonicModelManager.importFromZip(uri)
    }

    suspend fun importSupertonicFolder(treeUri: Uri): Result<SupertonicModelStatus> {
        supertonicEngine.unload()
        return supertonicModelManager.importFromFolderTree(treeUri)
    }

    suspend fun importSupertonicStyleFile(uri: Uri, displayName: String? = null): Result<SupertonicModelStatus> {
        return supertonicModelManager.importSingleVoiceStyle(uri, displayName)
    }

    suspend fun deleteSupertonicModel(): SupertonicModelStatus {
        supertonicEngine.unload()
        return supertonicModelManager.deleteModel()
    }

    fun setSupertonicVoice(voice: String) {
        supertonicModelManager.setSelectedVoice(voice)
    }

    fun setSupertonicTuning(tuning: SupertonicTuningConfig): SupertonicModelStatus {
        return supertonicModelManager.setTuning(tuning)
    }

    suspend fun playSupertonicTestSample(
        sampleText: String = "Selamat datang kembali, Tuan. Ada yang bisa Rem bantu hari ini?"
    ): Boolean {
        stopTtsImmediateInternal()
        cleanupStaleTtsCacheAsync()
        val myGen = playbackGen.incrementAndGet()
        if (supertonicEngine.isModelAvailable()) {
            val ok = tryPlaySupertonic(sampleText, myGen, ignoreMute = true)
            if (ok) return true
        }
        return tryPlayAndroidTts(sampleText, myGen, fallbackClip = null)
    }

    suspend fun playElevenLabsTestSample(
        sampleText: String = "Halo Tuan, suara ElevenLabs Rem aktif dalam bahasa Indonesia."
    ): Result<Unit> {
        if (!hasValidElevenLabsConfig()) {
            return Result.failure(IllegalStateException("API Key atau Voice ID ElevenLabs belum lengkap."))
        }
        stopTtsImmediateInternal()
        cleanupStaleTtsCacheAsync()
        val myGen = playbackGen.incrementAndGet()
        return tryPlayElevenLabsResult(sampleText, myGen, ignoreMute = true)
    }

    fun onAppBackground() {
        if (!isCallModeActive) {
            supertonicEngine.scheduleUnloadAsync()
        }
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

    fun setMuted(muted: Boolean) {
        setTtsMuted(muted)
        setClipMuted(muted)
    }

    fun playTts(text: String, isJapanese: Boolean, fallbackClip: String? = null) {
        if (isTtsMuted || text.isBlank()) {
            if (!fallbackClip.isNullOrBlank()) {
                playBundledAssetClip(fallbackClip)
            }
            return
        }

        val mode = engineMode
        if (mode == TtsEngineMode.CLIPS_ONLY) {
            if (!fallbackClip.isNullOrBlank()) {
                playBundledAssetClip(fallbackClip)
            }
            return
        }

        val hasElevenLabs = hasValidElevenLabsConfig()
        val hasFishKey = ApiKeyStore.getValue(AiConfigField.TTS_API_KEY, appContext).isNotBlank()
        if (mode == TtsEngineMode.FISH_AUDIO && !hasFishKey) {
            if (!fallbackClip.isNullOrBlank()) {
                playBundledAssetClip(fallbackClip)
            }
            return
        }
        if (mode == TtsEngineMode.ELEVENLABS && !hasElevenLabs) {
            if (!fallbackClip.isNullOrBlank()) {
                playBundledAssetClip(fallbackClip)
            }
            return
        }

        stopTts()
        cleanupStaleTtsCacheAsync()

        val myGen = playbackGen.incrementAndGet()
        activeFetchJob = scope.launch {
            var played = false
            when (mode) {
                TtsEngineMode.ELEVENLABS -> {
                    played = tryPlayElevenLabs(text, myGen)
                    if (!played && myGen == playbackGen.get() && !isTtsMuted && supertonicEngine.isModelAvailable()) {
                        played = tryPlaySupertonic(text, myGen)
                    }
                    if (!played && myGen == playbackGen.get() && !isTtsMuted) {
                        played = tryPlayAndroidTts(text, myGen, fallbackClip)
                    }
                }
                TtsEngineMode.FISH_AUDIO -> {
                    played = tryPlayFishAudio(text, isJapanese, myGen)
                }
                TtsEngineMode.SUPERTONIC_LOCAL -> {
                    played = tryPlaySupertonic(text, myGen)
                    if (!played && myGen == playbackGen.get() && !isTtsMuted) {
                        played = tryPlayAndroidTts(text, myGen, fallbackClip)
                    }
                }
                TtsEngineMode.ANDROID_LOCAL -> {
                    played = tryPlayAndroidTts(text, myGen, fallbackClip)
                }
                TtsEngineMode.AUTO -> {
                    if (hasElevenLabs) {
                        played = tryPlayElevenLabs(text, myGen)
                    }
                    if (!played && myGen == playbackGen.get() && !isTtsMuted && hasFishKey) {
                        played = tryPlayFishAudio(text, isJapanese, myGen)
                    }
                    if (!played && myGen == playbackGen.get() && !isTtsMuted && supertonicEngine.isModelAvailable()) {
                        played = tryPlaySupertonic(text, myGen)
                    }
                    if (!played && myGen == playbackGen.get() && !isTtsMuted) {
                        played = tryPlayAndroidTts(text, myGen, fallbackClip)
                    }
                }
                TtsEngineMode.CLIPS_ONLY -> Unit
            }

            if (myGen == playbackGen.get()) {
                activeFetchJob = null
            }

            if (!played && myGen == playbackGen.get() && !isTtsMuted) {
                if (activeBundledClip == null && androidLastUtteranceId == null) {
                    _isSpeaking.value = false
                    _mouthLevel.value = 0f
                }
                if (!fallbackClip.isNullOrBlank()) {
                    playBundledAssetClip(fallbackClip)
                }
            }
        }
    }

    private suspend fun tryPlayElevenLabs(
        rawText: String,
        myGen: Int,
        ignoreMute: Boolean = false
    ): Boolean = tryPlayElevenLabsResult(rawText, myGen, ignoreMute).isSuccess

    private suspend fun tryPlayElevenLabsResult(
        rawText: String,
        myGen: Int,
        ignoreMute: Boolean = false
    ): Result<Unit> {
        if (!hasValidElevenLabsConfig()) {
            return Result.failure(IllegalStateException("API Key atau Voice ID ElevenLabs belum lengkap."))
        }
        val normalized = IndonesianTtsNormalizer.normalize(rawText)
        val chunks = SseTagParser.splitForTts(normalized, minLen = 28, maxChunks = 16, maxTotalChars = 4000)
        if (chunks.isEmpty()) {
            return Result.failure(IllegalStateException("Teks uji kosong setelah normalisasi."))
        }

        val firstRes = fetchElevenLabsAudioResult(chunks.first())
        val firstBytes = firstRes.getOrElse { return Result.failure(it) }
        if ((!ignoreMute && isTtsMuted) || myGen != playbackGen.get()) {
            return Result.failure(IllegalStateException("Pemutaran dibatalkan atau suara sedang dibisukan."))
        }

        enqueueInMemoryAudioChunk(
            gen = myGen,
            chunkIndex = 0,
            bytes = firstBytes,
            ext = "mp3",
            playbackParams = PlaybackParameters.DEFAULT,
            replacePlaylist = true
        )

        for (idx in 1 until chunks.size) {
            if ((!ignoreMute && isTtsMuted) || myGen != playbackGen.get()) break
            val nextBytes = fetchElevenLabsAudioResult(chunks[idx]).getOrNull()
            if (nextBytes == null || (!ignoreMute && isTtsMuted) || myGen != playbackGen.get()) break
            enqueueInMemoryAudioChunk(
                gen = myGen,
                chunkIndex = idx,
                bytes = nextBytes,
                ext = "mp3",
                playbackParams = PlaybackParameters.DEFAULT,
                replacePlaylist = false
            )
        }
        return Result.success(Unit)
    }

    private suspend fun tryPlayFishAudio(
        text: String,
        isJapanese: Boolean,
        myGen: Int
    ): Boolean {
        val chunks = SseTagParser.splitForTts(text, minLen = 12, maxChunks = 4, maxTotalChars = 500)
        if (chunks.isEmpty()) return false

        val files = withContext(Dispatchers.IO) {
            coroutineScope {
                chunks.mapIndexed { idx, chunk ->
                    async {
                        fetchTtsChunkToFile(chunk, isJapanese, myGen, idx)
                    }
                }.awaitAll()
            }
        }.filterNotNull()

        if (isTtsMuted || myGen != playbackGen.get() || files.isEmpty()) {
            return false
        }

        stopAndroidTtsImmediate()
        activeBundledClip = null
        releaseFallbackPlayer()
        exoPlayer.setPlaybackParameters(PlaybackParameters.DEFAULT)
        val mediaItems = files.map { MediaItem.fromUri(Uri.fromFile(it)) }
        exoPlayer.setMediaItems(mediaItems)
        exoPlayer.prepare()
        exoPlayer.play()
        return true
    }

    private suspend fun tryPlaySupertonic(
        rawText: String,
        myGen: Int,
        ignoreMute: Boolean = false
    ): Boolean {
        if (!supertonicEngine.isModelAvailable()) return false
        val normalized = IndonesianTtsNormalizer.normalize(rawText)
        val chunks = SseTagParser.splitForTts(normalized, minLen = 40, maxChunks = 16, maxTotalChars = 4000)
        if (chunks.isEmpty()) return false

        val voiceName = supertonicModelManager.getSelectedVoiceFast()
        val tuning = supertonicModelManager.getTuning()
        val firstBytes = supertonicEngine.synthesizeChunkToWavBytes(
            text = chunks.first(),
            voiceName = voiceName,
            lang = "id",
            totalSteps = tuning.steps,
            speed = tuning.speed,
            blendVoice = tuning.blendVoice,
            blendRatio = tuning.blendRatio
        )
        if (firstBytes == null || (!ignoreMute && isTtsMuted) || myGen != playbackGen.get()) {
            return false
        }

        val playbackParams = if (abs(tuning.pitch - 1.0f) < 0.005f) {
            PlaybackParameters.DEFAULT
        } else {
            PlaybackParameters(1.0f, tuning.pitch)
        }
        stopAndroidTtsImmediate()
        activeBundledClip = null
        releaseFallbackPlayer()
        exoPlayer.setPlaybackParameters(playbackParams)
        val firstUri = inMemoryWavRegistry.register(myGen, 0, firstBytes)
        exoPlayer.setMediaItem(MediaItem.fromUri(firstUri))
        exoPlayer.prepare()
        exoPlayer.play()

        for (idx in 1 until chunks.size) {
            if ((!ignoreMute && isTtsMuted) || myGen != playbackGen.get()) break
            val nextBytes = supertonicEngine.synthesizeChunkToWavBytes(
                text = chunks[idx],
                voiceName = voiceName,
                lang = "id",
                totalSteps = tuning.steps,
                speed = tuning.speed,
                blendVoice = tuning.blendVoice,
                blendRatio = tuning.blendRatio
            )
            if (nextBytes == null || (!ignoreMute && isTtsMuted) || myGen != playbackGen.get()) break
            val nextUri = inMemoryWavRegistry.register(myGen, idx, nextBytes)
            val item = MediaItem.fromUri(nextUri)
            if (exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playbackState == Player.STATE_ENDED) {
                exoPlayer.setPlaybackParameters(playbackParams)
                exoPlayer.setMediaItem(item)
                exoPlayer.prepare()
                exoPlayer.play()
            } else {
                exoPlayer.addMediaItem(item)
            }
        }
        return true
    }

    private suspend fun tryPlayAndroidTts(
        rawText: String,
        myGen: Int,
        fallbackClip: String?
    ): Boolean {
        val normalized = IndonesianTtsNormalizer.normalize(rawText)
        val chunks = SseTagParser.splitForTts(normalized, minLen = 360, maxChunks = 12, maxTotalChars = 4000)
        if (chunks.isEmpty()) return false

        val ready = ensureAndroidTtsReady()
        if (!ready || isTtsMuted || myGen != playbackGen.get()) return false
        val tts = androidTts ?: return false

        activeBundledClip = null
        releaseFallbackPlayer()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()

        val lastIdx = chunks.lastIndex
        val lastUtterance = "rem_${myGen}_$lastIdx"
        androidLastUtteranceId = lastUtterance
        installAndroidUtteranceListener(myGen, fallbackClip)

        var anyQueued = false
        for ((idx, chunk) in chunks.withIndex()) {
            val uid = "rem_${myGen}_$idx"
            val qMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val rc = speakAndroidChunk(tts, chunk, uid, qMode)
            if (rc == TextToSpeech.SUCCESS) {
                anyQueued = true
            }
        }
        if (!anyQueued) {
            androidLastUtteranceId = null
            refreshCallAudioBusy()
        }
        return anyQueued
    }

    private fun installAndroidUtteranceListener(myGen: Int, fallbackClip: String?) {
        val tts = androidTts ?: return
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId == null || !utteranceId.startsWith("rem_${myGen}_")) return
                scope.launch {
                    if (isTtsMuted || myGen != playbackGen.get()) return@launch
                    _isSpeaking.value = true
                    refreshCallAudioBusy()
                    startAndroidPulseLoop(myGen)
                }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                if (utteranceId == null || !utteranceId.startsWith("rem_${myGen}_")) return
                lastRangePulseAtMs.set(android.os.SystemClock.uptimeMillis())
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == null || utteranceId != androidLastUtteranceId) return
                scope.launch {
                    if (myGen == playbackGen.get() && utteranceId == androidLastUtteranceId) {
                        stopAndroidTtsImmediate()
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                handleAndroidTtsError(utteranceId, myGen, fallbackClip)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                handleAndroidTtsError(utteranceId, myGen, fallbackClip)
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                scope.launch {
                    if (myGen == playbackGen.get()) {
                        stopAndroidTtsImmediate()
                    }
                }
            }
        })
    }

    private fun handleAndroidTtsError(utteranceId: String?, myGen: Int, fallbackClip: String?) {
        if (utteranceId != null && !utteranceId.startsWith("rem_${myGen}_")) return
        scope.launch {
            if (myGen == playbackGen.get()) {
                stopAndroidTtsImmediate()
                if (!fallbackClip.isNullOrBlank() && !isCallModeActive) {
                    playBundledAssetClip(fallbackClip)
                }
            }
        }
    }

    private suspend fun ensureAndroidTtsReady(): Boolean {
        val existingInit = androidTtsInit
        if (androidTts != null && existingInit != null) {
            val ok = withTimeoutOrNull(3_000L) { existingInit.await() } ?: false
            if (ok) {
                applyAndroidTtsUsage(isCallModeActive)
            }
            return ok
        }

        val deferred = CompletableDeferred<Boolean>()
        androidTtsInit = deferred
        val tts = runCatching {
            TextToSpeech(appContext) { status ->
                val instance = androidTts
                if (status == TextToSpeech.SUCCESS && instance != null) {
                    val resId = instance.setLanguage(Locale("id", "ID"))
                    val ok = if (resId == TextToSpeech.LANG_MISSING_DATA || resId == TextToSpeech.LANG_NOT_SUPPORTED) {
                        val resAlt = instance.setLanguage(Locale("in", "ID"))
                        if (resAlt == TextToSpeech.LANG_MISSING_DATA || resAlt == TextToSpeech.LANG_NOT_SUPPORTED) {
                            instance.setLanguage(Locale.getDefault()) >= TextToSpeech.LANG_AVAILABLE
                        } else true
                    } else true
                    if (ok) {
                        runCatching {
                            val bestVoice = instance.voices
                                ?.filter { v ->
                                    v.locale?.language in setOf("id", "in") && !v.isNetworkConnectionRequired
                                }
                                ?.maxWithOrNull(
                                    compareBy<android.speech.tts.Voice> { it.quality }
                                        .thenBy { -it.latency }
                                )
                            if (bestVoice != null) {
                                instance.voice = bestVoice
                            }
                            instance.setSpeechRate(1.02f)
                            instance.setPitch(1.0f)
                        }
                    }
                    deferred.complete(ok)
                } else {
                    deferred.complete(false)
                }
            }
        }.getOrElse {
            deferred.complete(false)
            null
        }
        androidTts = tts
        if (tts == null) {
            androidTtsInit = null
            return false
        }
        val ok = withTimeoutOrNull(3_000L) { deferred.await() } ?: false
        if (!ok) {
            runCatching { tts.shutdown() }
            androidTts = null
            androidTtsInit = null
        } else {
            applyAndroidTtsUsage(isCallModeActive)
        }
        return ok
    }

    private fun applyAndroidTtsUsage(inCall: Boolean) {
        val useCommunication = inCall && callAudioRouter.requiresCommunicationUsage.value
        val usage = if (useCommunication) {
            PlatformAudioAttributes.USAGE_VOICE_COMMUNICATION
        } else {
            PlatformAudioAttributes.USAGE_MEDIA
        }
        runCatching {
            androidTts?.setAudioAttributes(
                PlatformAudioAttributes.Builder()
                    .setContentType(PlatformAudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(usage)
                    .build()
            )
        }
    }

    private fun startAndroidPulseLoop(myGen: Int) {
        if (androidPulseJob?.isActive == true) return
        lastRangePulseAtMs.set(android.os.SystemClock.uptimeMillis())
        androidPulseJob = scope.launch {
            var phase = 0.0
            while (isActive && !isTtsMuted && myGen == playbackGen.get() && androidLastUtteranceId != null) {
                val now = android.os.SystemClock.uptimeMillis()
                val sinceWordMs = now - lastRangePulseAtMs.get()
                val wordBoost = if (sinceWordMs < 220L) 0.25f else 0f
                val wave = (0.32f + 0.45f * abs(sin(phase)).toFloat() + wordBoost).coerceIn(0.15f, 0.95f)
                _mouthLevel.value = wave
                phase += 0.65
                delay(55L) // ~18 Hz pulse lip-sync
            }
        }
    }

    private fun stopAndroidTtsImmediate() {
        androidLastUtteranceId = null
        androidPulseJob?.cancel()
        androidPulseJob = null
        runCatching { androidTts?.stop() }
        if (activeBundledClip == null) {
            _isSpeaking.value = false
            _mouthLevel.value = 0f
        }
        refreshCallAudioBusy()
    }

    fun playBundledAssetClip(filename: String) {
        if (isClipMuted || isCallModeActive || filename.isBlank()) return
        scope.launch {
            val isTtsActive = (_isSpeaking.value && activeBundledClip == null) ||
                (!isTtsMuted && (activeFetchJob?.isActive == true || callStreamJob?.isActive == true))
            if (isClipMuted || isCallModeActive || isTtsActive) return@launch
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
        callSentenceChannel?.close()
        callSentenceChannel = null
        callStreamJob?.cancel()
        callStreamJob = null
        stopAndroidTtsImmediate()
        if (activeBundledClip == null) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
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
        runCatching { appContext.unregisterComponentCallbacks(trimCallback) }
        supertonicEngine.setKeepWarm(false)
        callAudioRouter.exitCallMode()
        scope.launch {
            stopImmediateInternal()
            inMemoryWavRegistry.clear()
            runCatching { androidTts?.shutdown() }
            androidTts = null
            androidTtsInit = null
            exoPlayer.release()
        }
    }

    private fun cleanupStaleTtsCacheAsync() {
        scope.launch(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - 5 * 60_000L
            appContext.cacheDir.listFiles()?.forEach { f ->
                if (f.isFile &&
                    (f.name.startsWith("tts_") && f.name.endsWith(".mp3") ||
                        f.name.startsWith("sup_") && f.name.endsWith(".wav")) &&
                    f.lastModified() < cutoff
                ) {
                    runCatching { f.delete() }
                }
            }
        }
    }

    private suspend fun fetchTtsChunkToFile(
        text: String,
        isJapanese: Boolean,
        gen: Int,
        index: Int
    ): File? {
        val apiKey = ApiKeyStore.getValue(AiConfigField.TTS_API_KEY, appContext)
        if (apiKey.isBlank()) return null

        val ttsBase = ApiKeyStore.getValue(AiConfigField.TTS_BASE_URL, appContext)
            .ifBlank { DEFAULT_FISH_AUDIO_BASE }
        if (!ttsBase.startsWith("http://", ignoreCase = true) &&
            !ttsBase.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }
        val ttsModel = ApiKeyStore.getValue(AiConfigField.TTS_MODEL, appContext)
            .ifBlank { DEFAULT_TTS_MODEL }
        val ttsVoice = ApiKeyStore.getValue(AiConfigField.TTS_VOICE_ID, appContext)
            .ifBlank { DEFAULT_VOICE_ID }

        val cleaned = cleanTtsText(text)
        if (cleaned.isEmpty()) return null

        val japanese = if (isJapanese) cleaned else translateToJapanese(cleaned)
        val finalText = truncateTtsText(japanese, MAX_TTS_CHARS)
        if (finalText.isEmpty()) return null

        return runCatching {
            val bodyJson = json.encodeToString(
                FishAudioTtsRequestDto(
                    text = finalText,
                    reference_id = ttsVoice,
                    format = "mp3"
                )
            )
            val request = Request.Builder()
                .url(ttsBase)
                .header("Authorization", "Bearer $apiKey")
                .header("model", ttsModel)
                .header("Accept", "audio/mpeg")
                .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                val outFile = File(appContext.cacheDir, "tts_${gen}_${index}.mp3")
                outFile.writeBytes(bytes)
                outFile
            }
        }.getOrNull()
    }

    private suspend fun fetchElevenLabsAudioBytes(rawText: String): ByteArray? =
        fetchElevenLabsAudioResult(rawText).getOrNull()

    private suspend fun fetchElevenLabsAudioResult(rawText: String): Result<ByteArray> {
        val apiKey = ApiKeyStore.getValue(AiConfigField.ELEVENLABS_API_KEY, appContext).trim()
        val voiceId = ApiKeyStore.getValue(AiConfigField.ELEVENLABS_VOICE_ID, appContext).trim()
        if (apiKey.isBlank() || voiceId.isBlank()) {
            return Result.failure(IllegalStateException("API Key atau Voice ID ElevenLabs kosong."))
        }

        val rawBase = ApiKeyStore.getValue(AiConfigField.ELEVENLABS_BASE_URL, appContext)
            .trim()
            .ifBlank { DEFAULT_ELEVENLABS_BASE }
        if (!rawBase.startsWith("http://", ignoreCase = true) &&
            !rawBase.startsWith("https://", ignoreCase = true)
        ) {
            return Result.failure(IllegalStateException("Base URL ElevenLabs harus diawali http:// atau https://"))
        }

        val modelId = ApiKeyStore.getValue(AiConfigField.ELEVENLABS_MODEL, appContext)
            .trim()
            .ifBlank { DEFAULT_ELEVENLABS_MODEL }

        val cleaned = cleanTtsText(rawText)
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalStateException("Teks kosong setelah pembersihan."))
        }
        val finalText = truncateTtsText(cleaned, MAX_ELEVENLABS_CHARS)
        if (finalText.isEmpty()) {
            return Result.failure(IllegalStateException("Teks kosong."))
        }

        val url = buildElevenLabsStreamUrl(rawBase, voiceId)
        val bodyJson = buildElevenLabsRequestJson(finalText, modelId)

        return withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("xi-api-key", apiKey)
                    .header("Accept", "audio/mpeg")
                    .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                httpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val errBody = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                        val detail = parseElevenLabsErrorMessage(resp.code, errBody)
                        Log.w(TAG, detail)
                        throw IllegalStateException(detail)
                    }
                    val bytes = resp.body?.bytes()
                    if (bytes == null || bytes.isEmpty()) {
                        throw IllegalStateException("ElevenLabs mengembalikan audio kosong.")
                    }
                    bytes
                }
            }.onFailure { err ->
                Log.w(TAG, "ElevenLabs TTS request failed: ${err.message}")
            }
        }
    }

    private suspend fun translateToJapanese(text: String): String {
        val res = DirectLlmClient.complete(
            httpClient = httpClient,
            messages = listOf(
                ChatTurnDto(
                    role = "system",
                    content = "Terjemahkan teks Indonesia ke bahasa Jepang natural gaya sopan, " +
                        "memanggil lawan bicara \"ご主人様\". Output HANYA terjemahan Jepang, " +
                        "tanpa romaji, tanpa penjelasan."
                ),
                ChatTurnDto(role = "user", content = text)
            ),
            temperature = 0.3,
            maxTokens = 800
        )
        return res.getOrNull()?.takeIf { it.isNotBlank() } ?: text
    }

    private fun cleanTtsText(raw: String): String = raw
        .replace(Regex("""\*\*(.*?)\*\*"""), "$1")
        .replace(Regex("""\*(.*?)\*"""), "$1")
        .replace(Regex("""`([^`]+)`"""), "$1")
        .replace(Regex("""#{1,6}\s+"""), "")
        .replace(Regex("""\n[-*•]\s+"""), ". ")
        .replace(Regex("""\n+"""), " ")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()

    private fun truncateTtsText(text: String, max: Int): String {
        if (text.length <= max) return text
        val cut = text.take(max)
        val lastPunct = maxOf(
            cut.lastIndexOf('.'),
            cut.lastIndexOf('?'),
            cut.lastIndexOf('!'),
            cut.lastIndexOf(','),
            cut.lastIndexOf('。'),
            cut.lastIndexOf('？'),
            cut.lastIndexOf('！'),
            cut.lastIndexOf('、')
        )
        return if (lastPunct > max * 0.5) cut.substring(0, lastPunct + 1) else "$cut…"
    }

    companion object {
        private const val TAG = "TtsAudioManager"
        private const val DEFAULT_FISH_AUDIO_BASE = "https://api.fish.audio/v1/tts"
        private const val DEFAULT_TTS_MODEL = "s2.1-pro-free"
        private const val DEFAULT_VOICE_ID = "eb79df9571014449b42bcd869f86fe0a"
        private const val MAX_TTS_CHARS = 500
        private const val DEFAULT_ELEVENLABS_BASE = "https://api.elevenlabs.io/v1"
        private const val DEFAULT_ELEVENLABS_MODEL = "eleven_flash_v2_5"
        private const val MAX_ELEVENLABS_CHARS = 1200

        internal fun buildElevenLabsStreamUrl(rawBase: String, voiceId: String): String {
            var base = rawBase.trim().ifBlank { DEFAULT_ELEVENLABS_BASE }.trimEnd('/')
            val ttsIdx = base.indexOf("/text-to-speech", ignoreCase = true)
            if (ttsIdx > 0) {
                base = base.substring(0, ttsIdx).trimEnd('/')
            }
            val apiBase = if (base.endsWith("/v1")) base else "$base/v1"
            val encodedVoice = URLEncoder.encode(voiceId.trim(), "UTF-8").replace("+", "%20")
            return "$apiBase/text-to-speech/$encodedVoice/stream?output_format=mp3_44100_128"
        }

        internal fun parseElevenLabsErrorMessage(statusCode: Int, rawBody: String): String {
            val trimmed = rawBody.trim()
            if (trimmed.isEmpty()) return "ElevenLabs HTTP $statusCode"
            val parsed = runCatching {
                val root = Json.parseToJsonElement(trimmed) as? JsonObject ?: return@runCatching null
                val detail = root["detail"]
                when (detail) {
                    is JsonObject -> {
                        val msg = (detail["message"] as? JsonPrimitive)?.content?.trim()
                        val st = (detail["status"] as? JsonPrimitive)?.content?.trim()
                        msg?.takeIf { it.isNotEmpty() } ?: st?.takeIf { it.isNotEmpty() }
                    }
                    is JsonPrimitive -> detail.content.trim().takeIf { it.isNotEmpty() }
                    else -> (root["message"] as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() }
                }
            }.getOrNull()
            val reason = (parsed ?: trimmed).replace(Regex("""\s+"""), " ").take(160)
            return "ElevenLabs HTTP $statusCode: $reason"
        }

        internal fun buildElevenLabsRequestJson(text: String, modelId: String): String {
            val resolvedModel = modelId.trim().ifBlank { DEFAULT_ELEVENLABS_MODEL }
            val normalizedModel = resolvedModel.lowercase(Locale.ROOT)
            val supportsLanguageCode = normalizedModel.startsWith("eleven_flash") ||
                normalizedModel.startsWith("eleven_turbo_v2_5")
            return buildJsonObject {
                put("text", text)
                put("model_id", resolvedModel)
                if (supportsLanguageCode) {
                    put("language_code", "id")
                }
            }.toString()
        }

        internal fun shouldUseCommunicationStream(route: CallAudioRoute, hasA2dp: Boolean): Boolean =
            when (route) {
                CallAudioRoute.SPEAKER, CallAudioRoute.WIRED_HEADSET -> false
                CallAudioRoute.BLUETOOTH -> !hasA2dp
                CallAudioRoute.EARPIECE -> true
            }
    }
}
