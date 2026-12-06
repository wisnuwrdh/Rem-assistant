package com.ecosystemku.assistant.assist

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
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
 * Sesi ringkas yang langsung meneruskan pemicu gesture asisten sistem ke [RemAssistOverlayActivity]
 * lalu menutup jendela session kosong agar fokus Compose & keyboard IME tidak terhalang.
 */
class RemVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val overlayIntent = Intent(context, RemAssistOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        runCatching { context.startActivity(overlayIntent) }
        hide()
        finish()
    }
}
