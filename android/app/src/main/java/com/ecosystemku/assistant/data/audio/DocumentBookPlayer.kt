package com.ecosystemku.assistant.data.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.ecosystemku.assistant.R
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext

@OptIn(UnstableApi::class)
class DocumentBookPlayer(
    context: Context,
    private val onStateChanged: (ListeningPlayerState) -> Unit
) : SimpleBasePlayer(Looper.getMainLooper()) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val localPiperStore = LocalPiperModelStore(appContext)
    private val localPiperEngine = LocalPiperEngineHolder.acquire {
        LocalPiperTtsEngine(
            onBeforeNativeInit = { path -> localPiperStore.beginNativeInitAttempt(path) },
            onNativeInitSuccess = { localPiperStore.markNativeInitSuccess() },
            onNativeInitKotlinFailure = { localPiperStore.markNativeInitKotlinFailure() }
        )
    }
    private val bookmarkStore = BookBookmarkStore(
        appContext.getSharedPreferences("asisten_prefs", Context.MODE_PRIVATE)
    )

    private var activeSource: PlaybackSource.Document? = null
    private var sections: List<PlannedSection> = emptyList()
    private var currentSectionIndex: Int = 0
    private var currentSentenceIndex: Int = 0
    private var playbackSpeed: Float = 1.0f
    private var playWhenReadyState: Boolean = false
    private var playbackStateValue: Int = Player.STATE_IDLE
    private var isBufferingAudio: Boolean = false
    private var errorMsg: String? = null

    private var sleepTimerPreset: SleepTimerPreset = SleepTimerPreset.OFF
    private var sleepTimerRemainingMs: Long = 0L
    private var sleepTimerJob: Job? = null

    private val playGen = AtomicInteger(0)
    private var playbackJob: Job? = null
    private val audioTrackLock = Any()

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var engineReleased = false

    @Volatile
    private var artworkBytes: ByteArray? = null

    private var focusRequest: AudioFocusRequest? = null
    private var hasAudioFocus: Boolean = false
    private var noisyReceiverRegistered = false
    private var deviceCallbackRegistered = false

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && playWhenReadyState) {
                pausePlaybackInternal()
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (playWhenReadyState) {
                    pausePlaybackInternal()
                }
            }
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            emitCurrentState()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            emitCurrentState()
        }
    }

    init {
        registerSystemCallbacks()
        scope.launch(Dispatchers.IO) {
            artworkBytes = loadRemArtworkBytes()
            withContext(Dispatchers.Main.immediate) {
                if (sections.isNotEmpty()) invalidateState()
            }
        }
    }

    fun loadAndPlay(source: PlaybackSource.Document) {
        val planned = DocumentSpeechPlanner.plan(source.chunks)
        if (planned.isEmpty()) {
            errorMsg = "Dokumen ini tidak memiliki teks yang bisa dibacakan."
            activeSource = source
            sections = emptyList()
            playbackStateValue = Player.STATE_IDLE
            playWhenReadyState = false
            invalidateState()
            emitCurrentState()
            return
        }

        val savedBookmark = bookmarkStore.load(source.storageFilename)
        val targetChunk = (savedBookmark?.chunkIndex ?: source.initialChunkIndex)
            .coerceIn(0, planned.lastIndex)
        val maxSentence = planned[targetChunk].sentences.lastIndex.coerceAtLeast(0)
        val targetSentence = (savedBookmark?.sentenceIndex ?: source.initialSentenceIndex)
            .coerceIn(0, maxSentence)
        val targetSpeed = (savedBookmark?.playbackSpeed ?: playbackSpeed)
            .coerceIn(0.8f, 1.5f)

        activeSource = source
        sections = planned
        currentSectionIndex = targetChunk
        currentSentenceIndex = targetSentence
        playbackSpeed = targetSpeed
        errorMsg = null
        playbackStateValue = Player.STATE_READY

        startPlaybackFromCurrentPosition()
    }

    fun stepSentence(delta: Int) {
        val sec = sections.getOrNull(currentSectionIndex) ?: return
        if (sec.sentences.isEmpty()) return
        val nextSent = (currentSentenceIndex + delta).coerceIn(0, sec.sentences.lastIndex)
        if (nextSent == currentSentenceIndex && delta != 0) {
            if (delta > 0 && currentSectionIndex + 1 < sections.size) {
                seekInternal(currentSectionIndex + 1, 0)
            } else if (delta < 0 && currentSectionIndex > 0) {
                val prevSec = sections[currentSectionIndex - 1]
                seekInternal(currentSectionIndex - 1, prevSec.sentences.lastIndex.coerceAtLeast(0))
            }
            return
        }
        seekInternal(currentSectionIndex, nextSent)
    }

    fun setSleepTimer(preset: SleepTimerPreset) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerPreset = preset
        val duration = preset.durationMs
        if (duration == null) {
            sleepTimerRemainingMs = 0L
            emitCurrentState()
            return
        }
        if (duration <= 0L) {
            sleepTimerRemainingMs = 0L
            emitCurrentState()
            return
        }
        sleepTimerRemainingMs = duration
        emitCurrentState()
        sleepTimerJob = scope.launch {
            while (isActive && sleepTimerRemainingMs > 0L) {
                delay(1_000L)
                if (!playWhenReadyState) continue
                val (nextRem, expired) = DocumentBookPlayerHelpers.computeSleepTimerTick(
                    preset = sleepTimerPreset,
                    remainingMs = sleepTimerRemainingMs,
                    deltaMs = 1_000L
                )
                sleepTimerRemainingMs = nextRem
                emitCurrentState()
                if (expired) {
                    sleepTimerPreset = SleepTimerPreset.OFF
                    pausePlaybackInternal()
                    break
                }
            }
        }
    }

    fun clearSourceIfMatching(storageFilename: String) {
        if (activeSource?.storageFilename == storageFilename) {
            stopAndClearSource()
        } else {
            bookmarkStore.remove(storageFilename)
        }
    }

    fun stopAndClearSource() {
        cancelPlaybackCoroutineOnly()
        abandonAudioFocus()
        activeSource = null
        sections = emptyList()
        currentSectionIndex = 0
        currentSentenceIndex = 0
        playWhenReadyState = false
        isBufferingAudio = false
        playbackStateValue = Player.STATE_IDLE
        setSleepTimer(SleepTimerPreset.OFF)
        invalidateState()
        emitCurrentState()
    }

    fun pausePlaybackIfActive() {
        if (playWhenReadyState) {
            pausePlaybackInternal()
        }
    }

    fun getActiveStorageFilename(): String? = activeSource?.storageFilename

    fun getAudioOutputSnapshot(): Pair<String, Boolean> {
        val devices = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        }.getOrDefault(emptyArray())

        val btDevice = devices.firstOrNull { d ->
            d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                d.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                d.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                d.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }
        if (btDevice != null) {
            val product = btDevice.productName?.toString()?.trim().orEmpty()
            val label = if (product.isNotEmpty()) product else "Bluetooth"
            return label to true
        }

        val wired = devices.firstOrNull { d ->
            d.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                d.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                d.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                d.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        if (wired != null) {
            val product = wired.productName?.toString()?.trim().orEmpty()
            return (if (product.isNotEmpty()) product else "Headset Kabel") to false
        }
        return "Speaker" to false
    }

    override fun getState(): State {
        val builder = State.Builder()
        val commands = Player.Commands.Builder().apply {
            add(Player.COMMAND_PLAY_PAUSE)
            add(Player.COMMAND_STOP)
            add(Player.COMMAND_SET_SPEED_AND_PITCH)
            add(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)
            add(Player.COMMAND_GET_METADATA)
            add(Player.COMMAND_GET_TIMELINE)
            if (sections.isNotEmpty()) {
                add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                add(Player.COMMAND_SEEK_TO_MEDIA_ITEM)
                add(Player.COMMAND_SEEK_TO_DEFAULT_POSITION)
                if (currentSectionIndex < sections.lastIndex) {
                    add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    add(Player.COMMAND_SEEK_TO_NEXT)
                }
                if (currentSectionIndex > 0 || currentSentenceIndex >= 2) {
                    add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    add(Player.COMMAND_SEEK_TO_PREVIOUS)
                }
            }
        }.build()

        val sourceTitle = activeSource?.title.orEmpty()
        val art = artworkBytes
        val playlist = sections.mapIndexed { idx, sec ->
            val metadata = MediaMetadata.Builder()
                .setTitle(sec.title)
                .setAlbumTitle(sourceTitle)
                .setArtist("Rem Reader")
                .apply {
                    if (art != null) {
                        setArtworkData(art, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                    }
                }
                .build()
            val item = MediaItem.Builder()
                .setMediaId("${activeSource?.storageFilename ?: "book"}#$idx")
                .setMediaMetadata(metadata)
                .build()
            val secTotalMs = DocumentSpeechPlanner.estimateDurationMs(sec.totalChars, playbackSpeed)
            MediaItemData.Builder("${activeSource?.storageFilename ?: "book"}#$idx")
                .setMediaItem(item)
                .setMediaMetadata(metadata)
                .setDurationUs(if (secTotalMs > 0L) secTotalMs * 1000L else C.TIME_UNSET)
                .setIsSeekable(true)
                .build()
        }

        val (elapsedMs, _) = DocumentBookPlayerHelpers.computeElapsedMsForSection(
            section = sections.getOrNull(currentSectionIndex),
            sentenceIndex = currentSentenceIndex,
            speed = playbackSpeed
        )

        val effectiveState = when {
            sections.isEmpty() -> Player.STATE_IDLE
            isBufferingAudio && playWhenReadyState -> Player.STATE_BUFFERING
            else -> playbackStateValue
        }

        return builder
            .setAvailableCommands(commands)
            .setPlayWhenReady(playWhenReadyState, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(effectiveState)
            .setPlaylist(playlist)
            .setCurrentMediaItemIndex(if (playlist.isEmpty()) C.INDEX_UNSET else currentSectionIndex.coerceIn(0, playlist.lastIndex))
            .setContentPositionMs(PositionSupplier { elapsedMs })
            .setPlaybackParameters(PlaybackParameters(playbackSpeed))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build()
            )
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (playWhenReady) {
            if (sections.isNotEmpty()) {
                startPlaybackFromCurrentPosition()
            }
        } else {
            pausePlaybackInternal()
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(
        mediaItemIndex: Int,
        positionMs: Long,
        seekCommand: Int
    ): ListenableFuture<*> {
        if (sections.isEmpty()) return Futures.immediateVoidFuture()
        when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_NEXT -> {
                val target = DocumentBookPlayerHelpers.resolveNextTarget(currentSectionIndex, sections.size)
                if (target != null) seekInternal(target.first, target.second)
            }
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS -> {
                val target = DocumentBookPlayerHelpers.resolvePreviousTarget(currentSectionIndex, currentSentenceIndex)
                seekInternal(target.first, target.second)
            }
            Player.COMMAND_SEEK_TO_MEDIA_ITEM -> {
                val targetIdx = mediaItemIndex.coerceIn(0, sections.lastIndex)
                seekInternal(targetIdx, 0)
            }
            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_DEFAULT_POSITION -> {
                val secIdx = if (mediaItemIndex != C.INDEX_UNSET) {
                    mediaItemIndex.coerceIn(0, sections.lastIndex)
                } else {
                    currentSectionIndex
                }
                val sec = sections.getOrNull(secIdx) ?: return Futures.immediateVoidFuture()
                val totalMs = DocumentSpeechPlanner.estimateDurationMs(sec.totalChars, playbackSpeed)
                val fraction = if (totalMs > 0L && positionMs >= 0L) {
                    (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val targetSentence = DocumentBookPlayerHelpers.resolveSentencePositionFromFraction(
                    totalSentences = sec.sentences.size,
                    fraction = fraction
                )
                seekInternal(secIdx, targetSentence)
            }
            else -> {
                if (mediaItemIndex != C.INDEX_UNSET) {
                    seekInternal(mediaItemIndex.coerceIn(0, sections.lastIndex), 0)
                }
            }
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleSetPlaybackParameters(playbackParameters: PlaybackParameters): ListenableFuture<*> {
        val nextSpeed = playbackParameters.speed.coerceIn(0.8f, 1.5f)
        if (kotlin.math.abs(nextSpeed - playbackSpeed) >= 0.01f) {
            playbackSpeed = nextSpeed
            persistBookmark()
            if (playWhenReadyState && sections.isNotEmpty()) {
                startPlaybackFromCurrentPosition()
            } else {
                invalidateState()
                emitCurrentState()
            }
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleStop(): ListenableFuture<*> {
        pausePlaybackInternal()
        return Futures.immediateVoidFuture()
    }

    override fun handleRelease(): ListenableFuture<*> {
        cancelPlaybackCoroutineOnly()
        sleepTimerJob?.cancel()
        abandonAudioFocus()
        unregisterSystemCallbacks()
        if (!engineReleased) {
            engineReleased = true
            val engineToClose = LocalPiperEngineHolder.release()
            if (engineToClose != null) {
                CoroutineScope(Dispatchers.IO).launch { engineToClose.close() }
            }
        }
        scope.cancel()
        return Futures.immediateVoidFuture()
    }

    private fun seekInternal(targetChunk: Int, targetSentence: Int) {
        if (sections.isEmpty()) return
        val safeChunk = targetChunk.coerceIn(0, sections.lastIndex)
        val safeSent = targetSentence.coerceIn(0, sections[safeChunk].sentences.lastIndex.coerceAtLeast(0))
        currentSectionIndex = safeChunk
        currentSentenceIndex = safeSent
        errorMsg = null
        persistBookmark()
        if (playWhenReadyState) {
            startPlaybackFromCurrentPosition()
        } else {
            playbackStateValue = Player.STATE_READY
            invalidateState()
            emitCurrentState()
        }
    }

    private fun pausePlaybackInternal() {
        cancelPlaybackCoroutineOnly()
        abandonAudioFocus()
        playWhenReadyState = false
        isBufferingAudio = false
        if (sections.isNotEmpty()) {
            playbackStateValue = Player.STATE_READY
            persistBookmark()
        }
        invalidateState()
        emitCurrentState()
    }

    private fun startPlaybackFromCurrentPosition() {
        val source = activeSource ?: return
        if (sections.isEmpty()) return
        val status = localPiperStore.readStatus()
        val modelDirPath = status.modelDirPath
        if (!status.isInstalled || modelDirPath == null) {
            errorMsg = "Model Piper lokal belum terpasang. Buka Setelan → AI & Suara untuk mengimpor."
            playWhenReadyState = false
            isBufferingAudio = false
            playbackStateValue = Player.STATE_READY
            invalidateState()
            emitCurrentState()
            return
        }
        val quarantineReason = localPiperStore.consumeCrashLoopIfPending(modelDirPath)
        if (quarantineReason != null) {
            errorMsg = quarantineReason
            playWhenReadyState = false
            isBufferingAudio = false
            playbackStateValue = Player.STATE_READY
            invalidateState()
            emitCurrentState()
            return
        }

        if (!requestAudioFocus()) {
            errorMsg = "Gagal mendapatkan fokus audio perangkat."
            playWhenReadyState = false
            invalidateState()
            emitCurrentState()
            return
        }

        cancelPlaybackCoroutineOnly()
        val myGen = playGen.incrementAndGet()
        playWhenReadyState = true
        isBufferingAudio = true
        playbackStateValue = Player.STATE_READY
        errorMsg = null
        invalidateState()
        emitCurrentState()

        val modelDir = File(modelDirPath)
        val startChunk = currentSectionIndex.coerceIn(0, sections.lastIndex)
        val startSent = currentSentenceIndex.coerceIn(0, sections[startChunk].sentences.lastIndex.coerceAtLeast(0))

        playbackJob = scope.launch(Dispatchers.IO) {
            var track: AudioTrack? = null
            var trackRate = 0
            try {
                var c = startChunk
                var s = startSent
                var prefetchedKey: Triple<Int, Int, Float>? = null
                var prefetchedAudio: kotlinx.coroutines.Deferred<Result<LocalPiperAudio>>? = null

                while (isActive && myGen == playGen.get() && c < sections.size) {
                    val sec = sections[c]
                    if (s >= sec.sentences.size) {
                        if (sleepTimerPreset == SleepTimerPreset.END_OF_SECTION) {
                            withContext(Dispatchers.Main.immediate) {
                                if (myGen == playGen.get()) {
                                    currentSectionIndex = (c + 1).coerceAtMost(sections.lastIndex)
                                    currentSentenceIndex = 0
                                    sleepTimerPreset = SleepTimerPreset.OFF
                                    pausePlaybackInternal()
                                }
                            }
                            return@launch
                        }
                        c++
                        s = 0
                        continue
                    }

                    val rawSentence = sec.sentences[s]
                    val speedNow = playbackSpeed
                    val keyNow = Triple(c, s, speedNow)

                    withContext(Dispatchers.Main.immediate) {
                        if (myGen == playGen.get()) {
                            currentSectionIndex = c
                            currentSentenceIndex = s
                            emitCurrentState()
                        }
                    }

                    val synthResult = if (prefetchedKey == keyNow && prefetchedAudio != null) {
                        prefetchedAudio.await()
                    } else {
                        prefetchedAudio?.cancel()
                        val normalized = IndonesianTtsNormalizer.normalize(rawSentence)
                        localPiperEngine.synthesize(normalized, modelDir, speed = speedNow)
                    }

                    if (!isActive || myGen != playGen.get()) break

                    val audio = synthResult.getOrElse { err ->
                        withContext(Dispatchers.Main.immediate) {
                            if (myGen == playGen.get()) {
                                errorMsg = err.message ?: "Gagal menyintesis kalimat."
                                pausePlaybackInternal()
                            }
                        }
                        return@launch
                    }

                    // Lookahead kalimat berikutnya secara paralel selagi AudioTrack memutar kalimat ini.
                    val nextPos = findNextSentencePosition(c, s)
                    if (nextPos != null) {
                        val (nc, ns) = nextPos
                        val nextRaw = sections[nc].sentences[ns]
                        val nextNorm = IndonesianTtsNormalizer.normalize(nextRaw)
                        prefetchedKey = Triple(nc, ns, speedNow)
                        prefetchedAudio = async(Dispatchers.IO) {
                            localPiperEngine.synthesize(nextNorm, modelDir, speed = speedNow)
                        }
                    } else {
                        prefetchedKey = null
                        prefetchedAudio = null
                    }

                    if (track == null || trackRate != audio.sampleRate) {
                        stopAndReleaseTrack(track)
                        trackRate = audio.sampleRate
                        track = createMediaTrack(trackRate)
                        synchronized(audioTrackLock) { activeTrack = track }
                        track.play()
                    }

                    withContext(Dispatchers.Main.immediate) {
                        if (myGen == playGen.get()) {
                            isBufferingAudio = false
                            invalidateState()
                            emitCurrentState()
                        }
                    }

                    val ok = writeAudioToTrack(track, audio.samples, myGen)
                    if (!ok || !isActive || myGen != playGen.get()) break

                    s++
                    if (s >= sec.sentences.size) {
                        if (sleepTimerPreset == SleepTimerPreset.END_OF_SECTION) {
                            withContext(Dispatchers.Main.immediate) {
                                if (myGen == playGen.get()) {
                                    currentSectionIndex = (c + 1).coerceAtMost(sections.lastIndex)
                                    currentSentenceIndex = 0
                                    sleepTimerPreset = SleepTimerPreset.OFF
                                    pausePlaybackInternal()
                                }
                            }
                            return@launch
                        }
                        c++
                        s = 0
                    }

                    withContext(Dispatchers.Main.immediate) {
                        if (myGen == playGen.get() && c < sections.size) {
                            currentSectionIndex = c
                            currentSentenceIndex = s
                            persistBookmark()
                            invalidateState()
                            emitCurrentState()
                        }
                    }
                }

                if (isActive && myGen == playGen.get() && c >= sections.size) {
                    withContext(Dispatchers.Main.immediate) {
                        if (myGen == playGen.get()) {
                            currentSectionIndex = 0
                            currentSentenceIndex = 0
                            bookmarkStore.save(
                                source.storageFilename,
                                BookBookmark(0, 0, playbackSpeed, System.currentTimeMillis())
                            )
                            playWhenReadyState = false
                            isBufferingAudio = false
                            playbackStateValue = Player.STATE_ENDED
                            abandonAudioFocus()
                            invalidateState()
                            emitCurrentState()
                        }
                    }
                }
            } catch (_: CancellationException) {
                // Normal pause/seek cancellation
            } catch (t: Throwable) {
                Log.e(TAG, "Book playback error", t)
                withContext(Dispatchers.Main.immediate) {
                    if (myGen == playGen.get()) {
                        errorMsg = t.message ?: "Terjadi kesalahan pemutaran."
                        pausePlaybackInternal()
                    }
                }
            } finally {
                stopAndReleaseTrack(track)
                synchronized(audioTrackLock) {
                    if (activeTrack === track) activeTrack = null
                }
            }
        }
    }

    private fun findNextSentencePosition(chunkIdx: Int, sentIdx: Int): Pair<Int, Int>? {
        val curSec = sections.getOrNull(chunkIdx) ?: return null
        if (sentIdx + 1 < curSec.sentences.size) return chunkIdx to (sentIdx + 1)
        val nextChunk = chunkIdx + 1
        return if (nextChunk < sections.size && sections[nextChunk].sentences.isNotEmpty()) {
            nextChunk to 0
        } else null
    }

    private suspend fun writeAudioToTrack(
        track: AudioTrack,
        samples: FloatArray,
        myGen: Int
    ): Boolean {
        val shortSamples = ShortArray(samples.size) { i ->
            (samples[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
        }
        var offset = 0
        while (offset < shortSamples.size) {
            if (!coroutineContext.isActive || myGen != playGen.get() || !playWhenReadyState) {
                return false
            }
            val count = minOf(512, shortSamples.size - offset)
            val written = track.write(shortSamples, offset, count)
            if (written < 0) return false
            if (written == 0) {
                delay(5L)
                continue
            }
            offset += written
        }
        return true
    }

    private fun createMediaTrack(sampleRate: Int): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate / 4)
        return AudioTrack.Builder()
            .setAudioAttributes(
                PlatformAudioAttributes.Builder()
                    .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
                    .setContentType(PlatformAudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun stopAndReleaseTrack(track: AudioTrack?) {
        if (track == null) return
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.pause()
                track.flush()
            }
        }
        runCatching { track.stop() }
        runCatching { track.release() }
    }

    private fun cancelPlaybackCoroutineOnly() {
        playGen.incrementAndGet()
        playbackJob?.cancel()
        playbackJob = null
        val trackSnapshot = synchronized(audioTrackLock) {
            activeTrack.also { activeTrack = null }
        }
        stopAndReleaseTrack(trackSnapshot)
    }

    private fun persistBookmark() {
        val src = activeSource ?: return
        bookmarkStore.save(
            src.storageFilename,
            BookBookmark(
                chunkIndex = currentSectionIndex,
                sentenceIndex = currentSentenceIndex,
                playbackSpeed = playbackSpeed,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    private fun emitCurrentState() {
        val src = activeSource
        val curSec = sections.getOrNull(currentSectionIndex)
        val (elapsedMs, totalSecMs) = DocumentBookPlayerHelpers.computeElapsedMsForSection(
            section = curSec,
            sentenceIndex = currentSentenceIndex,
            speed = playbackSpeed
        )
        val remainingDocMs = DocumentSpeechPlanner.estimateRemainingMs(
            sections = sections,
            chunkIndex = currentSectionIndex,
            sentenceIndex = currentSentenceIndex,
            speed = playbackSpeed
        )
        val (outLabel, isBt) = getAudioOutputSnapshot()
        onStateChanged(
            ListeningPlayerState(
                isActive = src != null,
                isPlaying = playWhenReadyState,
                isBuffering = isBufferingAudio,
                storageFilename = src?.storageFilename.orEmpty(),
                documentTitle = src?.title.orEmpty(),
                documentExtension = src?.extension.orEmpty(),
                sectionTitle = curSec?.title.orEmpty(),
                sectionTitles = sections.map { it.title },
                currentSectionIndex = currentSectionIndex,
                totalSections = sections.size,
                currentSentenceIndex = currentSentenceIndex,
                totalSentencesInSection = curSec?.sentences?.size ?: 0,
                currentSentenceText = curSec?.sentences?.getOrNull(currentSentenceIndex).orEmpty(),
                playbackSpeed = playbackSpeed,
                elapsedInSectionMs = elapsedMs,
                totalSectionDurationMs = totalSecMs,
                remainingDocumentMs = remainingDocMs,
                sleepTimerPreset = sleepTimerPreset,
                sleepTimerRemainingMs = sleepTimerRemainingMs,
                audioOutputLabel = outLabel,
                isBluetoothOutput = isBt,
                errorMessage = errorMsg
            )
        )
    }

    private fun requestAudioFocus(): Boolean {
        if (hasAudioFocus) return true
        val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                PlatformAudioAttributes.Builder()
                    .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
                    .setContentType(PlatformAudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setOnAudioFocusChangeListener(audioFocusListener)
            .build()
            .also { focusRequest = it }
        val res = audioManager.requestAudioFocus(req)
        hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        val req = focusRequest ?: return
        if (hasAudioFocus) {
            runCatching { audioManager.abandonAudioFocusRequest(req) }
            hasAudioFocus = false
        }
    }

    private fun registerSystemCallbacks() {
        if (!noisyReceiverRegistered) {
            ContextCompat.registerReceiver(
                appContext,
                noisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        }
        if (!deviceCallbackRegistered) {
            audioManager.registerAudioDeviceCallback(deviceCallback, null)
            deviceCallbackRegistered = true
        }
    }

    private fun unregisterSystemCallbacks() {
        if (noisyReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(noisyReceiver) }
            noisyReceiverRegistered = false
        }
        if (deviceCallbackRegistered) {
            runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
            deviceCallbackRegistered = false
        }
    }

    private fun loadRemArtworkBytes(): ByteArray? {
        return runCatching {
            val bmp = BitmapFactory.decodeResource(appContext.resources, R.drawable.rem_chat_avatar)
                ?: return@runCatching null
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, baos)
            bmp.recycle()
            baos.toByteArray()
        }.getOrNull()
    }

    companion object {
        private const val TAG = "DocumentBookPlayer"
    }
}
