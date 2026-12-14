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

object RemCallServiceHost {
    @Volatile
    var onEndCallRequested: (() -> Unit)? = null

    @Volatile
    var isRunning: Boolean = false
        private set

    fun markRunning(running: Boolean) {
        isRunning = running
    }

    fun start(context: Context) {
        val app = context.applicationContext
        val intent = Intent(app, RemCallService::class.java).apply {
            action = RemCallService.ACTION_START
        }
        runCatching {
            ContextCompat.startForegroundService(app, intent)
        }
    }

    fun stop(context: Context) {
        val app = context.applicationContext
        val intent = Intent(app, RemCallService::class.java)
        runCatching {
            app.stopService(intent)
        }
    }
}

/**
 * Foreground Service (`microphone|mediaPlayback`) agar Mode Telepon Rem tetap aktif
 * dengan CPU WakeLock saat layar HP dimatikan atau dikunci.
 */
class RemCallService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_END_CALL) {
            RemCallServiceHost.onEndCallRequested?.invoke()
            releaseWakeLock()
            RemCallServiceHost.markRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        acquireWakeLock()
        RemCallServiceHost.markRunning(true)
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        RemCallServiceHost.onEndCallRequested?.invoke()
        super.onTaskRemoved(rootIntent)
        stopSelf()
    }

    override fun onDestroy() {
        RemCallServiceHost.markRunning(false)
        releaseWakeLock()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "EcosystemKu:RemCallWakeLock").apply {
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

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Panggilan Suara Rem",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Menjaga Mode Telepon Rem tetap aktif saat layar mati atau di latar belakang"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(DailyOsNotificationHelper.EXTRA_LAUNCH_ACTION, DailyOsNotificationHelper.ACTION_OPEN_ASISTEN)
        }
        val openPending = PendingIntent.getActivity(
            this,
            9101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val endIntent = Intent(this, RemCallService::class.java).apply {
            action = ACTION_END_CALL
        }
        val endPending = PendingIntent.getService(
            this,
            9102,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_rem)
            .setContentTitle("Panggilan dengan Rem")
            .setContentText("Mode Telepon aktif • layar boleh dimatikan")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentIntent(openPending)
            .addAction(0, "Akhiri", endPending)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "rem_call_foreground"
        const val NOTIFICATION_ID = 9100
        const val ACTION_START = "com.ecosystemku.assistant.CALL_SERVICE_START"
        const val ACTION_END_CALL = "com.ecosystemku.assistant.CALL_SERVICE_END"
        private const val MAX_WAKELOCK_MS = 3L * 60L * 60L * 1000L
    }
}
