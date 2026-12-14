package com.ecosystemku.assistant.assist

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import com.ecosystemku.assistant.MainActivity
import com.ecosystemku.assistant.notifications.DailyOsNotificationHelper
import com.ecosystemku.assistant.ui.assist.RemAssistOverlayActivity

/**
 * Menentukan target peluncuran saat Asisten Digital Default dipicu dari tombol Home / TWS.
 */
object AssistCallLaunchPolicy {
    const val PREFS_NAME = "asisten_prefs"
    const val PREF_TWS_ASSIST_DIRECT_CALL = "asisten_tws_assist_direct_call"

    fun isDirectCallPreferenceEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(PREF_TWS_ASSIST_DIRECT_CALL, false)
    }

    fun isBluetoothAudioConnected(context: Context): Boolean {
        val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }
            .getOrDefault(emptyList())
        if (outputs.any(::isBluetoothDevice)) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val commDevices = runCatching { audioManager.availableCommunicationDevices }
                .getOrDefault(emptyList())
            if (commDevices.any(::isBluetoothDevice)) return true
        }
        return false
    }

    private val SYSTEM_ASSIST_ACTIONS = setOf(
        "android.intent.action.ASSIST",
        "android.intent.action.VOICE_COMMAND",
        "android.intent.action.SEARCH_LONG_PRESS",
        "android.speech.action.VOICE_SEARCH_HANDS_FREE"
    )

    fun isSystemAssistAction(action: String?): Boolean = action in SYSTEM_ASSIST_ACTIONS

    fun shouldLaunchDirectCall(
        directCallEnabled: Boolean,
        bluetoothAudioConnected: Boolean
    ): Boolean = directCallEnabled && bluetoothAudioConnected

    fun shouldLaunchDirectCallForIntent(context: Context, action: String?): Boolean {
        if (!isSystemAssistAction(action)) return false
        return shouldLaunchDirectCall(
            directCallEnabled = isDirectCallPreferenceEnabled(context),
            bluetoothAudioConnected = isBluetoothAudioConnected(context)
        )
    }

    fun createAssistTargetIntent(context: Context, launchDirectCall: Boolean): Intent {
        val targetClass = if (launchDirectCall) {
            MainActivity::class.java
        } else {
            RemAssistOverlayActivity::class.java
        }
        return Intent(context, targetClass).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            if (launchDirectCall) {
                putExtra(
                    DailyOsNotificationHelper.EXTRA_LAUNCH_ACTION,
                    DailyOsNotificationHelper.ACTION_START_CALL
                )
            }
        }
    }

    private fun isBluetoothDevice(device: AudioDeviceInfo): Boolean {
        return device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                device.type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                device.type == AudioDeviceInfo.TYPE_HEARING_AID)
    }
}

/**
 * Mendaftarkan Rem sebagai aplikasi asisten digital default sistem (Default Digital Assistant).
 */
class RemVoiceInteractionService : VoiceInteractionService()

/**
 * Pabrik sesi interaksi suara/asisten untuk Android [VoiceInteractionService].
 */
class RemVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = RemVoiceInteractionSession(this)
}

/**
 * Companion [RecognitionService] yang wajib dideklarasikan oleh `VoiceInteractionServiceInfo`
 * agar Android OS menerima Rem sebagai layanan Asisten Digital Default (`ROLE_ASSISTANT`).
 * Input suara di dalam overlay & chat tetap memakai pipeline mikrofon Rem sendiri.
 */
class RemRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent, listener: Callback) {
        runCatching { listener.error(SpeechRecognizer.ERROR_CLIENT) }
    }

    override fun onCancel(listener: Callback) = Unit

    override fun onStopListening(listener: Callback) {
        runCatching { listener.error(SpeechRecognizer.ERROR_CLIENT) }
    }
}

/**
 * Sesi tanpa jendela UI bawaan yang meluncurkan [RemAssistOverlayActivity] atau langsung
 * membuka Mode Telepon di [MainActivity] saat dipicu dari TWS dan opsi terkait aktif.
 */
class RemVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        // Matikan jendela dialog kosong VoiceInteractionSession agar Activity tujuan
        // langsung menerima fokus sentuh & keyboard IME tanpa terhalang.
        setUiEnabled(false)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val launchDirectCall = AssistCallLaunchPolicy.shouldLaunchDirectCall(
            directCallEnabled = AssistCallLaunchPolicy.isDirectCallPreferenceEnabled(context),
            bluetoothAudioConnected = AssistCallLaunchPolicy.isBluetoothAudioConnected(context)
        )
        val targetIntent = AssistCallLaunchPolicy.createAssistTargetIntent(
            context = context,
            launchDirectCall = launchDirectCall
        )
        val launchedViaSession = runCatching {
            startAssistantActivity(targetIntent)
        }.isSuccess
        if (!launchedViaSession) {
            runCatching { context.startActivity(targetIntent) }
        }
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({ runCatching { finish() } }, 350L)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
