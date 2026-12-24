package com.ecosystemku.assistant.data.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ecosystemku.assistant.MainActivity
import com.ecosystemku.assistant.R
import com.ecosystemku.assistant.notifications.DailyOsNotificationHelper

/**
 * Foreground Service (`mediaPlayback`) agar Suara Alam tetap aktif di background,
 * saat layar HP mati, maupun setelah Assist Overlay ditutup.
 */
class AmbientPlaybackService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller = AmbientPlaybackController.getInstance(applicationContext)
        when (intent?.action) {
            ACTION_STOP -> {
                controller.stopFromService()
                releaseWakeLock()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                controller.togglePlaying()
                val st = controller.state.value
                if (!st.isPlaying || !st.hasActiveVolume) {
                    releaseWakeLock()
                    stopForegroundCompat()
                    stopSelf()
                    return START_NOT_STICKY
                }
                val notification = buildNotification(this, st)
                startForegroundCompat(notification)
                acquireWakeLock()
                return START_NOT_STICKY
            }
            else -> {
                val st = controller.state.value
                val notification = buildNotification(this, st)
                startForegroundCompat(notification)
                if (!st.isPlaying || !st.hasActiveVolume) {
                    releaseWakeLock()
                    stopForegroundCompat()
                    stopSelf()
                    return START_NOT_STICKY
                }
                acquireWakeLock()
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "EcosystemKu:AmbientWakeLock").apply {
            setReferenceCounted(false)
            acquire(MAX_WAKELOCK_MS)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    companion object {
        const val CHANNEL_ID = "rem_ambient_playback"
        const val NOTIFICATION_ID = 9200
        const val ACTION_START = "com.ecosystemku.assistant.AMBIENT_SERVICE_START"
        const val ACTION_TOGGLE_PAUSE = "com.ecosystemku.assistant.AMBIENT_SERVICE_TOGGLE_PAUSE"
        const val ACTION_STOP = "com.ecosystemku.assistant.AMBIENT_SERVICE_STOP"
        private const val MAX_WAKELOCK_MS = 8L * 60L * 60L * 1000L + 5L * 60L * 1000L

        fun start(context: Context) {
            val app = context.applicationContext
            val intent = Intent(app, AmbientPlaybackService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(app, intent)
            }
        }

        fun stop(context: Context) {
            val app = context.applicationContext
            val intent = Intent(app, AmbientPlaybackService::class.java)
            runCatching {
                app.stopService(intent)
            }
        }

        fun updateNotification(context: Context, state: AmbientUiState) {
            val app = context.applicationContext
            ensureChannel(app)
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            runCatching {
                nm.notify(NOTIFICATION_ID, buildNotification(app, state))
            }
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Suara Alam Rem",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Menjaga suara alam Rem tetap aktif di latar belakang atau saat layar mati"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }

        private fun buildNotification(context: Context, state: AmbientUiState): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(DailyOsNotificationHelper.EXTRA_LAUNCH_ACTION, DailyOsNotificationHelper.ACTION_OPEN_ASISTEN)
            }
            val openPending = PendingIntent.getActivity(
                context,
                9201,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val toggleIntent = Intent(context, AmbientPlaybackService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            }
            val togglePending = PendingIntent.getService(
                context,
                9202,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val stopIntent = Intent(context, AmbientPlaybackService::class.java).apply {
                action = ACTION_STOP
            }
            val stopPending = PendingIntent.getService(
                context,
                9203,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val activeTitle = state.activeLabel?.takeIf { it.isNotBlank() }
                ?: "${state.activeChannelCount} suara alam"
            val contentText = buildString {
                if (state.isPlaying) {
                    append(activeTitle)
                    if (state.timerMinutes > 0 && state.remainingSeconds > 0) {
                        append(" • mati dalam ")
                        append(AmbientFadeHelper.formatRemaining(state.remainingSeconds))
                    } else {
                        append(" • aktif di latar belakang")
                    }
                } else {
                    append("Dijeda • ")
                    append(activeTitle)
                }
            }

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif_rem)
                .setContentTitle("Suara Alam • Rem")
                .setContentText(contentText)
                .setOngoing(state.isPlaying)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(openPending)
                .addAction(0, if (state.isPlaying) "Jeda" else "Putar", togglePending)
                .addAction(0, "Matikan", stopPending)
                .build()
        }
    }
}
