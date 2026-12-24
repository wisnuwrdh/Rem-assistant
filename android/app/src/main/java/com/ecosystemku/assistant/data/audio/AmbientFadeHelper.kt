package com.ecosystemku.assistant.data.audio

import java.util.Locale

object AmbientFadeHelper {
    const val FADE_OUT_SECONDS = 15
    const val SPEAKING_DUCK_GAIN = 0.30f

    fun fadeMultiplier(timerEnabled: Boolean, remainingSeconds: Int): Float {
        if (!timerEnabled) return 1f
        if (remainingSeconds <= 0) return 0f
        if (remainingSeconds >= FADE_OUT_SECONDS) return 1f
        return (remainingSeconds.toFloat() / FADE_OUT_SECONDS.toFloat()).coerceIn(0f, 1f)
    }

    fun duckMultiplier(isCallModeActive: Boolean, isSpeaking: Boolean): Float = when {
        isCallModeActive -> 0f
        isSpeaking -> SPEAKING_DUCK_GAIN
        else -> 1f
    }

    fun effectiveGain(
        timerEnabled: Boolean,
        remainingSeconds: Int,
        isCallModeActive: Boolean,
        isSpeaking: Boolean
    ): Float = (
        fadeMultiplier(timerEnabled, remainingSeconds) *
            duckMultiplier(isCallModeActive, isSpeaking)
        ).coerceIn(0f, 1f)

    fun formatRemaining(remainingSeconds: Int): String {
        val safe = remainingSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }
}
