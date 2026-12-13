package com.ecosystemku.assistant.data.audio

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

/**
 * Jembatan ringan antara UI/ViewModel dan [RemMediaPlaybackService].
 * Memastikan pemutaran buku di background tetap sinkron dengan lockscreen `MediaSession`
 * dan tidak berbenturan dengan TTS chat/telepon pada [LocalPiperTtsEngine].
 */
object RemMediaControllerHost {
    private val _state = MutableStateFlow(ListeningPlayerState())
    val state: StateFlow<ListeningPlayerState> = _state.asStateFlow()

    private var servicePlayer: DocumentBookPlayer? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingDocument: PlaybackSource.Document? = null
    private var chatAudioManagerRef: WeakReference<TtsAudioManager>? = null

    fun registerChatAudioManager(manager: TtsAudioManager) {
        chatAudioManagerRef = WeakReference(manager)
    }

    fun pauseForChatTts() {
        servicePlayer?.pausePlaybackIfActive()
    }

    fun isListeningPlaybackActive(): Boolean {
        val st = _state.value
        return st.isActive && st.isPlaying
    }

    internal fun publishState(newState: ListeningPlayerState) {
        _state.value = newState
    }

    internal fun attachServicePlayer(player: DocumentBookPlayer) {
        servicePlayer = player
        val pending = pendingDocument
        pendingDocument = null
        if (pending != null) {
            chatAudioManagerRef?.get()?.stop()
            player.loadAndPlay(pending)
        }
    }

    internal fun detachServicePlayer(player: DocumentBookPlayer?) {
        if (servicePlayer === player) {
            servicePlayer = null
        }
        _state.value = ListeningPlayerState()
    }

    fun playDocument(context: Context, source: PlaybackSource.Document) {
        val appCtx = context.applicationContext
        chatAudioManagerRef?.get()?.stop()
        ensureControllerConnected(appCtx)

        val player = servicePlayer
        if (player != null) {
            player.loadAndPlay(source)
        } else {
            pendingDocument = source
        }
    }

    fun togglePlayPause() {
        val ctrl = mediaController
        val player = servicePlayer
        if (ctrl != null) {
            if (ctrl.isPlaying || _state.value.isPlaying) {
                ctrl.pause()
            } else {
                chatAudioManagerRef?.get()?.stop()
                ctrl.play()
            }
            return
        }
        if (player != null) {
            if (_state.value.isPlaying) {
                player.pause()
            } else {
                chatAudioManagerRef?.get()?.stop()
                player.play()
            }
        }
    }

    fun nextSection() {
        mediaController?.seekToNextMediaItem() ?: servicePlayer?.seekToNextMediaItem()
    }

    fun previousSection() {
        mediaController?.seekToPreviousMediaItem() ?: servicePlayer?.seekToPreviousMediaItem()
    }

    fun seekToSection(index: Int) {
        mediaController?.seekToDefaultPosition(index) ?: servicePlayer?.seekToDefaultPosition(index)
    }

    fun stepSentence(delta: Int) {
        servicePlayer?.stepSentence(delta)
    }

    fun seekToSentenceFraction(fraction: Float) {
        val st = _state.value
        val targetSent = DocumentBookPlayerHelpers.resolveSentencePositionFromFraction(
            totalSentences = st.totalSentencesInSection,
            fraction = fraction
        )
        val delta = targetSent - st.currentSentenceIndex
        if (delta != 0) {
            servicePlayer?.stepSentence(delta)
        }
    }

    fun setSpeed(speed: Float) {
        val safe = speed.coerceIn(0.8f, 1.5f)
        mediaController?.setPlaybackSpeed(safe) ?: servicePlayer?.setPlaybackSpeed(safe)
    }

    fun setSleepTimer(preset: SleepTimerPreset) {
        servicePlayer?.setSleepTimer(preset)
    }

    fun clearIfMatching(storageFilename: String) {
        servicePlayer?.clearSourceIfMatching(storageFilename)
    }

    fun stopAndClear() {
        servicePlayer?.stopAndClearSource()
    }

    private fun ensureControllerConnected(appContext: Context) {
        runCatching {
            appContext.startService(Intent(appContext, RemMediaPlaybackService::class.java))
        }
        if (mediaController != null || controllerFuture != null) return
        val token = SessionToken(appContext, ComponentName(appContext, RemMediaPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    mediaController = future.get()
                }.onFailure {
                    controllerFuture = null
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }
}
