package com.ecosystemku.assistant.data.audio

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.ecosystemku.assistant.MainActivity
import com.ecosystemku.assistant.R

@OptIn(UnstableApi::class)
class RemMediaPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var bookPlayer: DocumentBookPlayer? = null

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

        val player = DocumentBookPlayer(this) { state ->
            RemMediaControllerHost.publishState(state)
        }.also {
            bookPlayer = it
            RemMediaControllerHost.attachServicePlayer(it)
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

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        RemMediaControllerHost.detachServicePlayer(bookPlayer)
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        bookPlayer = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "rem_media_playback"
        const val EXTRA_OPEN_LISTENING_PLAYER = "extra_open_listening_player"
    }
}
