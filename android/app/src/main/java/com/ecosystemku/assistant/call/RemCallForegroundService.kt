package com.ecosystemku.assistant.call

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ecosystemku.assistant.MainActivity
import com.ecosystemku.assistant.R
import com.ecosystemku.assistant.data.audio.BluetoothCallAudioMode
import com.ecosystemku.assistant.data.audio.CallAudioRoute
import com.ecosystemku.assistant.notifications.DailyOsNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground Service untuk menjaga sesi Mode Telepon Rem tetap aktif saat layar dikunci
 * atau aplikasi berada di latar belakang, lengkap dengan `PARTIAL_WAKE_LOCK` dan notifikasi
 * kontrol persisten (**Mute** & **Tutup**).
 */
class RemCallForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var hasEnteredForeground = false

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        observeCallState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_MUTE -> {
                if (!hasEnteredForeground) {
                    enterForeground(buildNotification(RemCallCoordinator.state.value))
                }
                if (RemCallCoordinator.isCallActive()) {
                    RemCallCoordinator.toggleMicMute()
                } else {
                    shutdownService()
                }
            }
            ACTION_END_CALL -> {
                RemCallCoordinator.endCall(fromService = true)
                shutdownService()
            }
            ACTION_START_CALL, null -> {
                enterForeground(buildNotification(RemCallCoordinator.state.value))
                acquireWakeLock()
                val playConnectTone = intent?.getBooleanExtra(EXTRA_PLAY_CONNECT_TONE, false) == true
                val sessionId = intent?.getLongExtra(EXTRA_SESSION_ID, 0L) ?: 0L
                val started = RemCallCoordinator.ensureCallStartedFromService(
                    context = this,
                    sessionIdOverride = sessionId,
                    playConnectTone = playConnectTone
                )
                if (!started) {
                    shutdownService()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stateObserverJob?.cancel()
        stateObserverJob = null
        releaseWakeLock()
        if (RemCallCoordinator.isCallActive()) {
            RemCallCoordinator.endCall(fromService = true)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun observeCallState() {
        stateObserverJob?.cancel()
        stateObserverJob = serviceScope.launch {
            RemCallCoordinator.state
                .map { st ->
                    NotificationRenderKey(
                        isCallActive = st.isCallActive,
                        isMicMuted = st.isMicMuted,
                        isThinking = st.isThinking,
                        isSpeaking = st.isSpeaking || st.isCallAudioBusy,
                        isListening = st.isRecognizerListening,
                        speechError = st.speechError,
                        route = st.callAudioRoute,
                        btMode = st.bluetoothAudioMode,
                        callStartedAtMs = st.callStartedAtMs
                    )
                }
                .distinctUntilChanged()
                .collect { key ->
                    if (!key.isCallActive) {
                        if (hasEnteredForeground) {
                            shutdownService()
                        }
                        return@collect
                    }
                    val notification = buildNotification(RemCallCoordinator.state.value)
                    if (!hasEnteredForeground) {
                        enterForeground(notification)
                    } else {
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                        nm?.notify(NOTIFICATION_ID, notification)
                    }
                }
        }
    }

    private fun enterForeground(notification: Notification) {
        val hasMicPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val primaryType = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                if (hasMicPerm) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            }
            else -> 0
        }

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, primaryType)
            hasEnteredForeground = true
        } catch (_: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                    hasEnteredForeground = true
                }
            }
        }
    }

    private fun shutdownService() {
        hasEnteredForeground = false
        releaseWakeLock()
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun acquireWakeLock() {
        val existing = wakeLock
        if (existing != null && existing.isHeld) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
        }
        runCatching { lock.acquire(WAKE_LOCK_TIMEOUT_MS) }
        wakeLock = lock
    }

    private fun releaseWakeLock() {
        val lock = wakeLock ?: return
        wakeLock = null
        runCatching {
            if (lock.isHeld) {
                lock.release()
            }
        }
    }

    private fun buildNotification(state: RemCallSessionState): Notification {
        ensureChannel(this)
        val statusText = buildNotificationStatusText(state)

        val openCallIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(DailyOsNotificationHelper.EXTRA_LAUNCH_ACTION, DailyOsNotificationHelper.ACTION_OPEN_ASISTEN)
        }
        val contentPending = PendingIntent.getActivity(
            this,
            REQ_OPEN_CALL,
            openCallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val muteIntent = Intent(this, RemCallForegroundService::class.java).apply {
            action = ACTION_TOGGLE_MUTE
        }
        val mutePending = PendingIntent.getService(
            this,
            REQ_TOGGLE_MUTE,
            muteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val endIntent = Intent(this, RemCallForegroundService::class.java).apply {
            action = ACTION_END_CALL
        }
        val endPending = PendingIntent.getService(
            this,
            REQ_END_CALL,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val muteLabel = if (state.isMicMuted) "Bunyikan" else "Mute"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_rem)
            .setColor(0xFF5B9CF6.toInt())
            .setContentTitle("Sedang menelepon Rem...")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setUsesChronometer(true)
            .setWhen(state.callStartedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis())
            .setContentIntent(contentPending)
            .addAction(0, muteLabel, mutePending)
            .addAction(0, "Tutup", endPending)
            .build()
    }

    private data class NotificationRenderKey(
        val isCallActive: Boolean,
        val isMicMuted: Boolean,
        val isThinking: Boolean,
        val isSpeaking: Boolean,
        val isListening: Boolean,
        val speechError: String?,
        val route: CallAudioRoute,
        val btMode: BluetoothCallAudioMode,
        val callStartedAtMs: Long
    )

    companion object {
        const val CHANNEL_ID = "rem_call_ongoing"
        const val NOTIFICATION_ID = 4102

        const val ACTION_START_CALL = "com.ecosystemku.assistant.call.ACTION_START_CALL"
        const val ACTION_TOGGLE_MUTE = "com.ecosystemku.assistant.call.ACTION_TOGGLE_MUTE"
        const val ACTION_END_CALL = "com.ecosystemku.assistant.call.ACTION_END_CALL"
        const val EXTRA_PLAY_CONNECT_TONE = "extra_play_connect_tone"
        const val EXTRA_SESSION_ID = "extra_session_id"

        private const val REQ_OPEN_CALL = 41020
        private const val REQ_TOGGLE_MUTE = 41021
        private const val REQ_END_CALL = 41022
        private const val WAKE_LOCK_TAG = "RemAssistant:CallWakeLock"
        private const val WAKE_LOCK_TIMEOUT_MS = 4L * 60L * 60L * 1000L

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) != null) return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Panggilan Mode Telepon Rem",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Menjaga panggilan suara Rem tetap aktif saat layar dikunci dengan tombol Mute & Tutup."
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }

        fun startServiceForCall(
            context: Context,
            sessionId: Long = 0L,
            playConnectTone: Boolean = false
        ) {
            val app = context.applicationContext
            ensureChannel(app)
            val intent = Intent(app, RemCallForegroundService::class.java).apply {
                action = ACTION_START_CALL
                putExtra(EXTRA_SESSION_ID, sessionId)
                putExtra(EXTRA_PLAY_CONNECT_TONE, playConnectTone)
            }
            ContextCompat.startForegroundService(app, intent)
        }

        fun stopServiceAfterCall(context: Context) {
            val app = context.applicationContext
            val intent = Intent(app, RemCallForegroundService::class.java)
            runCatching { app.stopService(intent) }
        }

        internal fun buildNotificationStatusText(state: RemCallSessionState): String {
            val phaseText = when {
                state.isMicMuted -> "Mikrofon dibisukan"
                state.isSpeaking || state.isCallAudioBusy -> "Rem berbicara…"
                state.isThinking -> "Berpikir…"
                state.speechError != null -> state.speechError
                state.isRecognizerListening -> "Mendengarkan…"
                else -> "Menyiapkan mikrofon…"
            }
            val routeSuffix = when (state.callAudioRoute) {
                CallAudioRoute.BLUETOOTH -> when (state.bluetoothAudioMode) {
                    BluetoothCallAudioMode.TWS_MIC_SCO -> "TWS (Mic SCO)"
                    BluetoothCallAudioMode.HYBRID_AUTO_SWITCH -> "TWS (Hybrid)"
                    BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC -> "TWS (Suara Jernih)"
                }
                CallAudioRoute.WIRED_HEADSET -> "Headset"
                CallAudioRoute.SPEAKER -> "Speaker"
                CallAudioRoute.EARPIECE -> "Earpiece"
            }
            return "$phaseText · $routeSuffix"
        }
    }
}
