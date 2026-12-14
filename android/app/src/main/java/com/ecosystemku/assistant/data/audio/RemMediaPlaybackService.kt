package com.ecosystemku.assistant.data.audio

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.ecosystemku.assistant.MainActivity
import com.ecosystemku.assistant.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class RemMediaPlaybackService : MediaSessionService() {

    private enum class ActiveMode { NONE, BOOK, MUSIC }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null
    private var bookPlayer: DocumentBookPlayer? = null
    private var musicPlayer: ExoPlayer? = null
    private var activeMode: ActiveMode = ActiveMode.NONE

    private var activePlaylist: List<LocalMusicTrack> = emptyList()
    private var musicErrorMsg: String? = null
    private var musicSleepPreset: SleepTimerPreset = SleepTimerPreset.OFF
    private var musicSleepRemainingMs: Long = 0L
    private var musicSleepJob: Job? = null
    private var musicTickerJob: Job? = null

    private val musicPlayerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (activeMode == ActiveMode.MUSIC) {
                if (isPlaying) startMusicTicker() else stopMusicTicker()
                publishMusicState()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (activeMode == ActiveMode.MUSIC) {
                if (playbackState == Player.STATE_ENDED && musicSleepPreset == SleepTimerPreset.END_OF_SECTION) {
                    musicSleepPreset = SleepTimerPreset.OFF
                    musicSleepRemainingMs = 0L
                }
                publishMusicState()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (activeMode == ActiveMode.MUSIC) {
                if (musicSleepPreset == SleepTimerPreset.END_OF_SECTION &&
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                ) {
                    musicSleepPreset = SleepTimerPreset.OFF
                    musicSleepRemainingMs = 0L
                    musicPlayer?.pause()
                }
                musicErrorMsg = null
                publishMusicState()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (activeMode == ActiveMode.MUSIC) publishMusicState()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            if (activeMode == ActiveMode.MUSIC) publishMusicState()
        }

        override fun onPlayerError(error: PlaybackException) {
            if (activeMode == ActiveMode.MUSIC) {
                musicErrorMsg = "Gagal memutar lagu: ${error.errorCodeName}"
                publishMusicState()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.app_name)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_notif_rem)
            }
        setMediaNotificationProvider(notificationProvider)

        val docPlayer = DocumentBookPlayer(this) { state ->
            if (activeMode == ActiveMode.BOOK) {
                RemMediaControllerHost.publishState(state)
            }
        }.also {
            bookPlayer = it
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_LISTENING_PLAYER, true)
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            9021,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, docPlayer)
            .setSessionActivity(sessionActivity)
            .build()

        RemMediaControllerHost.attachService(this, docPlayer)
    }

    private fun ensureMusicPlayer(): ExoPlayer {
        val existing = musicPlayer
        if (existing != null) return existing
        return ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setMaxSeekToPreviousPositionMs(Long.MAX_VALUE)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ALL
                addListener(musicPlayerListener)
            }
            .also { musicPlayer = it }
    }

    fun playDocumentSource(source: PlaybackSource.Document) {
        val exo = musicPlayer
        if (exo != null) {
            stopMusicTicker()
            cancelMusicSleepTimer()
            exo.pause()
            exo.clearMediaItems()
        }
        activePlaylist = emptyList()
        activeMode = ActiveMode.BOOK
        val docPlayer = bookPlayer ?: return
        if (mediaSession?.player !== docPlayer) {
            mediaSession?.setPlayer(docPlayer)
        }
        docPlayer.loadAndPlay(source)
    }

    fun playMusicPlaylist(source: PlaybackSource.AudioPlaylist) {
        if (source.tracks.isEmpty()) return
        bookPlayer?.stopAndClearSource()
        activeMode = ActiveMode.MUSIC
        activePlaylist = source.tracks
        musicErrorMsg = null
        cancelMusicSleepTimer()

        val exo = ensureMusicPlayer()
        if (mediaSession?.player !== exo) {
            mediaSession?.setPlayer(exo)
        }

        val mediaItems = source.tracks.map { track ->
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album.ifBlank { "Musik Lokal" })
                .apply {
                    val art = track.albumArtUri
                    if (!art.isNullOrBlank()) {
                        setArtworkUri(Uri.parse(art))
                    }
                }
                .build()
            MediaItem.Builder()
                .setMediaId("music:${track.contentUri}")
                .setUri(Uri.parse(track.contentUri))
                .setMediaMetadata(metadata)
                .build()
        }
        val safeIndex = source.startIndex.coerceIn(0, mediaItems.lastIndex)
        exo.shuffleModeEnabled = source.shuffleEnabled
        exo.setMediaItems(mediaItems, safeIndex, 0L)
        exo.prepare()
        exo.play()
        publishMusicState()
    }

    fun pauseIfPlaying() {
        when (activeMode) {
            ActiveMode.BOOK -> bookPlayer?.pausePlaybackIfActive()
            ActiveMode.MUSIC -> musicPlayer?.pause()
            ActiveMode.NONE -> Unit
        }
    }

    fun setSleepTimer(preset: SleepTimerPreset) {
        if (activeMode == ActiveMode.BOOK) {
            bookPlayer?.setSleepTimer(preset)
            return
        }
        if (activeMode != ActiveMode.MUSIC) return
        cancelMusicSleepTimer()
        musicSleepPreset = preset
        val dur = preset.durationMs
        if (dur == null || dur <= 0L) {
            musicSleepRemainingMs = 0L
            publishMusicState()
            return
        }
        musicSleepRemainingMs = dur
        publishMusicState()
        musicSleepJob = serviceScope.launch {
            while (isActive && musicSleepRemainingMs > 0L) {
                delay(1_000L)
                if (musicPlayer?.isPlaying != true) continue
                val (nextRem, expired) = DocumentBookPlayerHelpers.computeSleepTimerTick(
                    preset = musicSleepPreset,
                    remainingMs = musicSleepRemainingMs,
                    deltaMs = 1_000L
                )
                musicSleepRemainingMs = nextRem
                publishMusicState()
                if (expired) {
                    musicSleepPreset = SleepTimerPreset.OFF
                    musicPlayer?.pause()
                    publishMusicState()
                    break
                }
            }
        }
    }

    fun stopAndClearActive() {
        stopMusicTicker()
        cancelMusicSleepTimer()
        when (activeMode) {
            ActiveMode.BOOK -> bookPlayer?.stopAndClearSource()
            ActiveMode.MUSIC -> {
                musicPlayer?.pause()
                musicPlayer?.clearMediaItems()
                activePlaylist = emptyList()
                RemMediaControllerHost.publishState(ListeningPlayerState())
            }
            ActiveMode.NONE -> RemMediaControllerHost.publishState(ListeningPlayerState())
        }
        activeMode = ActiveMode.NONE
    }

    fun toggleShuffle() {
        val exo = musicPlayer ?: return
        if (activeMode != ActiveMode.MUSIC) return
        exo.shuffleModeEnabled = !exo.shuffleModeEnabled
        publishMusicState()
    }

    fun cycleRepeatMode() {
        val exo = musicPlayer ?: return
        if (activeMode != ActiveMode.MUSIC) return
        exo.repeatMode = when (exo.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        publishMusicState()
    }

    private fun startMusicTicker() {
        if (musicTickerJob?.isActive == true) return
        musicTickerJob = serviceScope.launch {
            while (isActive && activeMode == ActiveMode.MUSIC) {
                publishMusicState()
                delay(500L)
            }
        }
    }

    private fun stopMusicTicker() {
        musicTickerJob?.cancel()
        musicTickerJob = null
    }

    private fun cancelMusicSleepTimer() {
        musicSleepJob?.cancel()
        musicSleepJob = null
        musicSleepPreset = SleepTimerPreset.OFF
        musicSleepRemainingMs = 0L
    }

    private fun publishMusicState() {
        if (activeMode != ActiveMode.MUSIC || activePlaylist.isEmpty()) return
        val exo = musicPlayer ?: return
        val idx = exo.currentMediaItemIndex.coerceIn(0, activePlaylist.lastIndex)
        val track = activePlaylist[idx]
        val durMs = exo.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: track.durationMs
        val posMs = exo.currentPosition.coerceAtLeast(0L).let { pos ->
            if (durMs > 0L) pos.coerceAtMost(durMs) else pos
        }
        val (outLabel, isBt) = bookPlayer?.getAudioOutputSnapshot() ?: ("Speaker" to false)
        RemMediaControllerHost.publishState(
            ListeningPlayerState(
                isActive = true,
                isPlaying = exo.isPlaying,
                isBuffering = exo.playbackState == Player.STATE_BUFFERING,
                isMusicMode = true,
                storageFilename = track.contentUri,
                documentTitle = track.title,
                documentExtension = "MUSIK",
                artistName = track.artist,
                albumArtUri = track.albumArtUri,
                activeContentUri = track.contentUri,
                shuffleEnabled = exo.shuffleModeEnabled,
                repeatMode = exo.repeatMode,
                sectionTitle = track.title,
                sectionTitles = activePlaylist.map { "${it.title} — ${it.artist}" },
                currentSectionIndex = idx,
                totalSections = activePlaylist.size,
                currentSentenceIndex = 0,
                totalSentencesInSection = 1,
                currentSentenceText = track.album,
                playbackSpeed = exo.playbackParameters.speed,
                elapsedInSectionMs = posMs,
                totalSectionDurationMs = durMs,
                remainingDocumentMs = (durMs - posMs).coerceAtLeast(0L),
                sleepTimerPreset = musicSleepPreset,
                sleepTimerRemainingMs = musicSleepRemainingMs,
                audioOutputLabel = outLabel,
                isBluetoothOutput = isBt,
                errorMessage = musicErrorMsg
            )
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        stopMusicTicker()
        cancelMusicSleepTimer()
        RemMediaControllerHost.detachService(this, bookPlayer)
        mediaSession?.release()
        mediaSession = null
        musicPlayer?.removeListener(musicPlayerListener)
        musicPlayer?.release()
        musicPlayer = null
        bookPlayer?.release()
        bookPlayer = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "rem_media_playback"
        const val EXTRA_OPEN_LISTENING_PLAYER = "extra_open_listening_player"
    }
}
