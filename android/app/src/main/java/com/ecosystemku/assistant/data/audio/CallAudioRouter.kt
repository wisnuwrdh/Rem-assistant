package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build

/**
 * Mengelola mode audio komunikasi (MODE_IN_COMMUNICATION), AudioFocus, dan
 * routing Speaker / Earpiece selama Mode Telepon Rem berlangsung.
 */
class CallAudioRouter(context: Context) {
    private val audioManager = context.applicationContext
        .getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var isInCallMode = false
    private var previousMode = AudioManager.MODE_NORMAL
    @Suppress("DEPRECATION")
    private var previousSpeakerOn = false
    private var focusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { /* managed per call */ }

    fun enterCallMode(speakerOn: Boolean) {
        if (!isInCallMode) {
            previousMode = runCatching { audioManager.mode }.getOrDefault(AudioManager.MODE_NORMAL)
            @Suppress("DEPRECATION")
            previousSpeakerOn = runCatching { audioManager.isSpeakerphoneOn }.getOrDefault(false)
            isInCallMode = true
        }

        requestCallAudioFocus()
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        }
        setSpeakerEnabled(speakerOn)
    }

    fun setSpeakerEnabled(speakerOn: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = runCatching { audioManager.availableCommunicationDevices }.getOrNull().orEmpty()
            val targetDevice = if (speakerOn) {
                devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            } else {
                devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                    ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
            }
            val routed = if (targetDevice != null) {
                runCatching { audioManager.setCommunicationDevice(targetDevice) }.getOrDefault(false)
            } else {
                if (!speakerOn) {
                    runCatching { audioManager.clearCommunicationDevice() }
                }
                false
            }
            if (!routed) {
                @Suppress("DEPRECATION")
                runCatching { audioManager.isSpeakerphoneOn = speakerOn }
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching { audioManager.isSpeakerphoneOn = speakerOn }
        }
    }

    fun exitCallMode() {
        if (!isInCallMode) return
        isInCallMode = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        }
        @Suppress("DEPRECATION")
        runCatching { audioManager.isSpeakerphoneOn = previousSpeakerOn }
        runCatching { audioManager.mode = previousMode }
        focusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
    }

    private fun requestCallAudioFocus() {
        if (focusRequest != null) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .build()
        val rc = runCatching { audioManager.requestAudioFocus(req) }
            .getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        if (rc == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            focusRequest = req
        }
    }
}
