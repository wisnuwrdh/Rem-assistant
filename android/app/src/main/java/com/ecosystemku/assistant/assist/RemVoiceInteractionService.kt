package com.ecosystemku.assistant.assist

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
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
 * Sesi tanpa jendela UI bawaan yang langsung meluncurkan [RemAssistOverlayActivity]
 * lewat `startAssistantActivity` (beserta fallback `context.startActivity`) saat dipicu gesture asisten.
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
        val overlayIntent = Intent(context, RemAssistOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        val launchedViaSession = runCatching {
            startAssistantActivity(overlayIntent)
        }.isSuccess
        if (!launchedViaSession) {
            runCatching { context.startActivity(overlayIntent) }
        }
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({ runCatching { finish() } }, 350L)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
