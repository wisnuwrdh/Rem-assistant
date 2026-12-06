package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.media.AudioAttributes as PlatformAudioAttributes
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
import com.ecosystemku.assistant.data.local.ApiKeyStore
import com.ecosystemku.assistant.data.network.ChatTurnDto
import com.ecosystemku.assistant.data.network.DirectLlmClient
import com.ecosystemku.assistant.data.network.SseTagParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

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
                            if (!streamStillProducing) {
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

    @Volatile
    private var isChatAudioSuppressed: Boolean = false

    private fun isEffectiveTtsMuted(inCall: Boolean = isCallModeActive): Boolean =
        shouldSuppressChatAudio(isTtsMuted, isChatAudioSuppressed, inCall)

    private fun isEffectiveClipMuted(): Boolean =
        isClipMuted || (!isCallModeActive && isChatAudioSuppressed)

    private fun refreshCallAudioBusy() {
        val exoActive = (exoPlayer.playbackState == Player.STATE_READY && exoPlayer.playWhenReady) ||
            exoPlayer.playbackState == Player.STATE_BUFFERING
        _isCallAudioBusy.value = computeCallAudioBusy(isCallStreamFeeding, isCallTtsFetching, exoActive)
    }

    private fun resolveConfiguredCandidates(): List<Pair<TtsProvider, TtsProviderConfig>> =
        TtsProviderRegistry.resolveCandidates(engineMode) { id ->
            ApiKeyStore.getTtsProviderConfig(id, appContext)
        }

    fun getActiveProviderAndConfig(): Pair<TtsProvider, TtsProviderConfig>? =
        resolveConfiguredCandidates().firstOrNull()

    fun getActiveLanguageCode(): String =
        getActiveProviderAndConfig()?.second?.languageCode ?: TtsLanguagePreset.INDONESIAN

    fun getCallEngineLabel(): String {
        if (isTtsMuted) return "Suara Dibisukan"
        val active = getActiveProviderAndConfig()
        return if (active != null) {
            "${active.first.spec.displayName} · Cloud"
        } else {
            "Klip Bawaan"
        }
    }

    fun enterCallMode(preferSpeakerWhenNoExternal: Boolean = true) {
        scope.launch {
            isCallModeActive = true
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
        scope.launch {
            stopImmediateInternal()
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
    }

    private fun enqueueInMemoryAudioChunk(
        gen: Int,
        chunkIndex: Int,
        bytes: ByteArray,
        ext: String,
        replacePlaylist: Boolean = false
    ) {
        activeBundledClip = null
        releaseFallbackPlayer()
        val memUri = inMemoryWavRegistry.register(gen, chunkIndex, bytes, ext = ext)
        val item = MediaItem.fromUri(memUri)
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
    }

    fun startCallSpeechStream() = startSpeechStream(inCall = true)

    fun startSpeechStream(inCall: Boolean) {
        if (isEffectiveTtsMuted(inCall)) return
        if (inCall && !isCallModeActive) return
        if (getActiveProviderAndConfig() == null) return

        stopTtsImmediateInternal()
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
            var anyAudioQueued = false
            var lastErrorMsg: String? = null
            var abortedOnInitialError = false
            try {
                for (firstSentence in channel) {
                    if (abortedOnInitialError || isEffectiveTtsMuted(inCall) || myGen != playbackGen.get() || (inCall && !isCallModeActive)) break
                    val batchBuilder = StringBuilder(firstSentence.trim())
                    while (batchBuilder.length < 420) {
                        val extra = channel.tryReceive().getOrNull()?.trim() ?: break
                        if (extra.isNotBlank()) {
                            if (batchBuilder.isNotEmpty()) batchBuilder.append(' ')
                            batchBuilder.append(extra)
                        }
                    }

                    val defaultLang = getActiveLanguageCode()
                    val segments = SseTagParser.extractSpeechSegments(batchBuilder.toString(), defaultLang)
                    for (seg in segments) {
                        if (abortedOnInitialError || isEffectiveTtsMuted(inCall) || myGen != playbackGen.get() || (inCall && !isCallModeActive)) break
                        val normalized = IndonesianTtsNormalizer.normalizeForLanguage(seg.text, seg.languageCode)
                        if (!hasSpeakableContent(normalized)) continue
                        val subChunks = SseTagParser.splitForTts(
                            text = normalized,
                            minLen = 28,
                            maxChunks = 16,
                            maxTotalChars = 4000
                        )
                        for (sub in subChunks) {
                            if (abortedOnInitialError || isEffectiveTtsMuted(inCall) || myGen != playbackGen.get() || (inCall && !isCallModeActive)) break
                            if (!hasSpeakableContent(sub)) continue
                            val res = synthesizeWithFailover(sub, seg.languageCode)
                            res.onSuccess { payload ->
                                if (!isEffectiveTtsMuted(inCall) && myGen == playbackGen.get() && (!inCall || isCallModeActive)) {
                                    enqueueInMemoryAudioChunk(
                                        gen = myGen,
                                        chunkIndex = memChunkIdx,
                                        bytes = payload.bytes,
                                        ext = payload.extension,
                                        replacePlaylist = memChunkIdx == 0
                                    )
                                    memChunkIdx++
                                    anyAudioQueued = true
                                }
                            }.onFailure { err ->
                                lastErrorMsg = err.message ?: "Gagal menyintesis suara Cloud TTS."
                                if (!anyAudioQueued) {
                                    abortedOnInitialError = true
                                }
                            }
                        }
                    }
                    if (abortedOnInitialError) break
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
                    if (exoEnded && activeBundledClip == null) {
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
        fallbackClip: String? = null
    ) {
        val inCallSnapshot = isCallModeActive
        if (isEffectiveTtsMuted(inCallSnapshot) || text.isBlank()) {
            if (!fallbackClip.isNullOrBlank()) {
                playBundledAssetClip(fallbackClip)
            }
            return
        }

        val active = getActiveProviderAndConfig()
        if (engineMode == TtsEngineMode.CLIPS_ONLY || active == null) {
            if (!fallbackClip.isNullOrBlank()) {
                playBundledAssetClip(fallbackClip)
            }
            return
        }

        stopTtsImmediateInternal()
        val myGen = playbackGen.incrementAndGet()
        val resolvedLang = TtsLanguagePreset.normalizeCode(targetLanguage, fallback = active.second.languageCode)
        isCallTtsFetching = inCallSnapshot
        refreshCallAudioBusy()

        activeFetchJob = scope.launch {
            try {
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

    private suspend fun synthesizeAndQueueSegments(
        segments: List<SpeechSegment>,
        myGen: Int,
        inCall: Boolean
    ): Result<Unit> {
        if (segments.isEmpty()) {
            return Result.failure(IllegalStateException("Teks TTS kosong."))
        }
        var chunkIdx = 0
        var anyQueued = false
        var lastError: Throwable? = null

        for (seg in segments) {
            if (isEffectiveTtsMuted(inCall) || myGen != playbackGen.get() || (inCall && !isCallModeActive)) break
            val normalized = IndonesianTtsNormalizer.normalizeForLanguage(seg.text, seg.languageCode)
            if (!hasSpeakableContent(normalized)) continue
            val chunks = SseTagParser.splitForTts(normalized, minLen = 28, maxChunks = 16, maxTotalChars = 4000)
            for (chunk in chunks) {
                if (isEffectiveTtsMuted(inCall) || myGen != playbackGen.get() || (inCall && !isCallModeActive)) break
                if (!hasSpeakableContent(chunk)) continue
                val res = synthesizeWithFailover(chunk, seg.languageCode)
                res.onSuccess { payload ->
                    if (!isEffectiveTtsMuted(inCall) && myGen == playbackGen.get() && (!inCall || isCallModeActive)) {
                        enqueueInMemoryAudioChunk(
                            gen = myGen,
                            chunkIndex = chunkIdx,
                            bytes = payload.bytes,
                            ext = payload.extension,
                            replacePlaylist = chunkIdx == 0
                        )
                        chunkIdx++
                        anyQueued = true
                    }
                }.onFailure { err ->
                    lastError = err
                    if (!anyQueued) {
                        return Result.failure(err)
                    }
                }
            }
        }

        return if (anyQueued) {
            Result.success(Unit)
        } else {
            Result.failure(lastError ?: IllegalStateException("Gagal memutar suara Cloud TTS."))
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
        callAudioRouter.exitCallMode()
        scope.launch {
            stopImmediateInternal()
            inMemoryWavRegistry.clear()
            exoPlayer.release()
        }
    }

    companion object {
        private const val TAG = "TtsAudioManager"

        internal fun computeCallAudioBusy(
            isStreamFeeding: Boolean,
            isFetching: Boolean,
            isExoActive: Boolean
        ): Boolean = isStreamFeeding || isFetching || isExoActive

        internal fun shouldSuppressChatAudio(
            isMuted: Boolean,
            isChatSuppressed: Boolean,
            inCall: Boolean
        ): Boolean = isMuted || (isChatSuppressed && !inCall)

        internal fun hasSpeakableContent(text: String): Boolean =
            text.any { it.isLetterOrDigit() }

        fun formatErrorBanner(rawMessage: String): String {
            val clean = rawMessage.trim()
            if (clean.isEmpty()) return "Gagal menyintesis suara Cloud TTS."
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
    }
}
