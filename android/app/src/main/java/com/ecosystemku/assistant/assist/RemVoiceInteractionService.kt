package com.ecosystemku.assistant.assist

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.ecosystemku.assistant.MainActivity
import com.ecosystemku.assistant.call.RemCallForegroundService
import com.ecosystemku.assistant.data.audio.CallAudioRouter
import com.ecosystemku.assistant.data.local.ApiKeyStore
import com.ecosystemku.assistant.notifications.DailyOsNotificationHelper
import com.ecosystemku.assistant.ui.assist.RemAssistOverlayActivity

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
 * Sesi tanpa jendela UI bawaan yang memeriksa preferensi [AssistTriggerAction]:
 * - Langsung memulai [RemCallForegroundService] (background call + nada sambung singkat) bila kondisi
 *   Auto-Call terpenuhi dan izin mikrofon tersedia, atau
 * - Meluncurkan [RemAssistOverlayActivity] lewat `startAssistantActivity` (beserta fallback).
 */
class RemVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        // Matikan jendela dialog kosong VoiceInteractionSession agar overlay Activity
        // langsung menerima fokus sentuh & keyboard IME tanpa terhalang.
        setUiEnabled(false)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        ApiKeyStore.init(context)
        val prefs = context.getSharedPreferences("asisten_prefs", Context.MODE_PRIVATE)
        val action = AssistTriggerAction.fromKey(prefs.getString(AssistTriggerAction.PREF_KEY, null))
        val isBtConnected = CallAudioRouter.isBluetoothAudioConnected(context)
        val hasMicPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val isLlmReady = ApiKeyStore.isLlmConfigured(context)

        val outcome = AssistTriggerDecisionLogic.decide(
            action = action,
            isBluetoothConnected = isBtConnected,
            hasMicPermission = hasMicPerm,
            isLlmConfigured = isLlmReady
        )

        var finishDelayMs = 350L
        when (outcome) {
            AssistLaunchOutcome.START_BACKGROUND_CALL -> {
                val startedService = runCatching {
                    RemCallForegroundService.startServiceForCall(
                        context = context,
                        playConnectTone = true
                    )
                }.isSuccess
                if (startedService) {
                    finishDelayMs = 1_000L
                } else {
                    launchFallbackCallActivity()
                }
            }
            AssistLaunchOutcome.OPEN_OVERLAY_NEED_MIC_PERMISSION -> {
                launchAssistOverlay(fallbackReason = RemAssistOverlayActivity.REASON_MIC_PERMISSION)
            }
            AssistLaunchOutcome.OPEN_OVERLAY_NEED_LLM_SETUP -> {
                launchAssistOverlay(fallbackReason = RemAssistOverlayActivity.REASON_LLM_NOT_CONFIGURED)
            }
            AssistLaunchOutcome.OPEN_OVERLAY_DEFAULT -> {
                launchAssistOverlay(fallbackReason = null)
            }
        }

        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({ runCatching { finish() } }, finishDelayMs)
    }

    private fun launchAssistOverlay(fallbackReason: String?) {
        val overlayIntent = Intent(context, RemAssistOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            if (!fallbackReason.isNullOrBlank()) {
                putExtra(RemAssistOverlayActivity.EXTRA_AUTO_CALL_FALLBACK_REASON, fallbackReason)
            }
        }
        val launchedViaSession = runCatching {
            startAssistantActivity(overlayIntent)
        }.isSuccess
        if (!launchedViaSession) {
            runCatching { context.startActivity(overlayIntent) }
        }
    }

    private fun launchFallbackCallActivity() {
        val callIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(DailyOsNotificationHelper.EXTRA_LAUNCH_ACTION, DailyOsNotificationHelper.ACTION_START_CALL)
        }
        val launchedViaSession = runCatching {
            startAssistantActivity(callIntent)
        }.isSuccess
        if (!launchedViaSession) {
            runCatching { context.startActivity(callIntent) }
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
