package com.ecosystemku.assistant.data.audio

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Jembatan ringan antara UI/ViewModel dan [RemMediaPlaybackService].
 * Mengelola pemutaran dokumen (`@listeningbook`) maupun musik lokal (`@playmusic`)
 * secara sinkron dengan lockscreen `MediaSession` dan anti-bentrok dengan TTS chat.
 */
object RemMediaControllerHost {
    private val _state = MutableStateFlow(ListeningPlayerState())
    val state: StateFlow<ListeningPlayerState> = _state.asStateFlow()

    private var serviceRef: RemMediaPlaybackService? = null
    private var servicePlayer: DocumentBookPlayer? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingSource: PlaybackSource? = null
    private val chatAudioManagers = CopyOnWriteArrayList<WeakReference<TtsAudioManager>>()

    fun registerChatAudioManager(manager: TtsAudioManager) {
        chatAudioManagers.removeAll { it.get() == null || it.get() === manager }
        chatAudioManagers.add(WeakReference(manager))
    }

    private fun stopRegisteredChatAudioManagers() {
        chatAudioManagers.forEach { ref ->
            val mgr = ref.get()
            if (mgr != null) {
                mgr.stop()
            } else {
                chatAudioManagers.remove(ref)
            }
        }
    }

    fun pauseForChatTts() {
        serviceRef?.pauseIfPlaying() ?: servicePlayer?.pausePlaybackIfActive()
    }

    fun isListeningPlaybackActive(): Boolean {
        val st = _state.value
        return st.isActive && st.isPlaying
    }

    internal fun publishState(newState: ListeningPlayerState) {
        _state.value = newState
    }

    internal fun attachService(service: RemMediaPlaybackService, player: DocumentBookPlayer) {
        serviceRef = service
        servicePlayer = player
        val pending = pendingSource
        pendingSource = null
        when (pending) {
            is PlaybackSource.Document -> {
                stopRegisteredChatAudioManagers()
                service.playDocumentSource(pending)
            }
            is PlaybackSource.AudioPlaylist -> {
                stopRegisteredChatAudioManagers()
                service.playMusicPlaylist(pending)
            }
            else -> Unit
        }
    }

    internal fun detachService(service: RemMediaPlaybackService, player: DocumentBookPlayer?) {
        if (serviceRef === service) serviceRef = null
        if (servicePlayer === player) servicePlayer = null
        _state.value = ListeningPlayerState()
    }

    fun playDocument(context: Context, source: PlaybackSource.Document) {
        val appCtx = context.applicationContext
        stopRegisteredChatAudioManagers()
        ensureControllerConnected(appCtx)

        val svc = serviceRef
        if (svc != null) {
            svc.playDocumentSource(source)
        } else {
            pendingSource = source
        }
    }

    fun playMusic(context: Context, source: PlaybackSource.AudioPlaylist) {
        if (source.tracks.isEmpty()) return
        val appCtx = context.applicationContext
        stopRegisteredChatAudioManagers()
        ensureControllerConnected(appCtx)

        val svc = serviceRef
        if (svc != null) {
            svc.playMusicPlaylist(source)
        } else {
            pendingSource = source
        }
    }

    fun togglePlayPause() {
        val ctrl = mediaController
        val activePlayer = ctrl ?: servicePlayer
        if (ctrl != null) {
            if (ctrl.isPlaying || _state.value.isPlaying) {
                ctrl.pause()
            } else {
                stopRegisteredChatAudioManagers()
                ctrl.play()
            }
            return
        }
        if (activePlayer != null) {
            if (_state.value.isPlaying) {
                activePlayer.pause()
            } else {
                stopRegisteredChatAudioManagers()
                activePlayer.play()
            }
        }
    }

    fun nextSection() {
        val st = _state.value
        val activePlayer: Player? = mediaController ?: servicePlayer
        if (st.isMusicMode && activePlayer != null && !activePlayer.hasNextMediaItem() && st.totalSections > 1) {
            activePlayer.seekToDefaultPosition(0)
        } else {
            activePlayer?.seekToNextMediaItem()
        }
    }

    fun previousSection() {
        val st = _state.value
        val activePlayer: Player? = mediaController ?: servicePlayer
        if (st.isMusicMode && activePlayer != null && !activePlayer.hasPreviousMediaItem() && st.totalSections > 1) {
            activePlayer.seekToDefaultPosition(st.totalSections - 1)
        } else {
            activePlayer?.seekToPreviousMediaItem()
        }
    }

    fun seekToSection(index: Int) {
        mediaController?.seekToDefaultPosition(index) ?: servicePlayer?.seekToDefaultPosition(index)
    }

    fun stepSentence(delta: Int) {
        if (_state.value.isMusicMode) {
            val ctrl = mediaController ?: return
            val targetMs = (ctrl.currentPosition + delta * 10_000L).coerceAtLeast(0L)
            ctrl.seekTo(targetMs)
        } else {
            servicePlayer?.stepSentence(delta)
        }
    }

    fun seekToFraction(fraction: Float) {
        val st = _state.value
        if (st.isMusicMode) {
            val ctrl = mediaController ?: return
            val dur = st.totalSectionDurationMs
            if (dur > 0L) {
                ctrl.seekTo((fraction.coerceIn(0f, 1f) * dur).toLong())
            }
            return
        }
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

    fun toggleShuffle() {
        serviceRef?.toggleShuffle()
    }

    fun cycleRepeatMode() {
        serviceRef?.cycleRepeatMode()
    }

    fun setSleepTimer(preset: SleepTimerPreset) {
        serviceRef?.setSleepTimer(preset)
    }

    fun clearIfMatching(storageFilename: String) {
        if (!_state.value.isMusicMode) {
            servicePlayer?.clearSourceIfMatching(storageFilename)
        }
    }

    fun stopAndClear() {
        serviceRef?.stopAndClearActive() ?: servicePlayer?.stopAndClearSource()
    }

    fun handleMediaControlCommand(command: String): String {
        val st = _state.value
        if (!st.isActive) {
            return "Tidak ada musik atau bacaan yang sedang diputar"
        }
        return when (command.lowercase()) {
            "stop" -> {
                stopAndClear()
                "Pemutaran dihentikan"
            }
            "pause" -> {
                if (st.isPlaying) togglePlayPause()
                "Pemutaran dijeda"
            }
            "resume" -> {
                if (!st.isPlaying) togglePlayPause()
                "Pemutaran dilanjutkan"
            }
            "next" -> {
                nextSection()
                if (st.isMusicMode) "Lanjut ke lagu berikutnya" else "Lanjut ke bagian berikutnya"
            }
            "previous" -> {
                previousSection()
                if (st.isMusicMode) "Kembali ke lagu sebelumnya" else "Kembali ke bagian sebelumnya"
            }
            else -> {
                stopAndClear()
                "Pemutaran dihentikan"
            }
        }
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
