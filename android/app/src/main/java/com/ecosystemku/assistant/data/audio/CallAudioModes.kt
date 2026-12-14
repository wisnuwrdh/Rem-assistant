package com.ecosystemku.assistant.data.audio

/**
 * Mode penggunaan mikrofon saat perangkat Bluetooth TWS tersambung pada Mode Telepon.
 */
enum class TwsMicMode(
    val key: String,
    val label: String,
    val description: String
) {
    PHONE_MIC(
        key = "phone_mic",
        label = "Mic HP (Jernih)",
        description = "Suara TTS keluar jernih via A2DP ke TWS, mikrofon tetap memakai mic HP."
    ),
    TWS_HYBRID(
        key = "tws_hybrid",
        label = "Mic TWS (Hybrid)",
        description = "Pindah ke mic TWS (SCO) saat kamu bicara lalu kembali ke A2DP jernih saat Rem menjawab."
    ),
    TWS_SCO_INSTANT(
        key = "tws_sco",
        label = "Mic TWS (Instan)",
        description = "Mengunci jalur panggilan SCO agar mic TWS aktif tanpa jeda transisi (kualitas suara telepon)."
    );

    companion object {
        fun fromKey(raw: String?): TwsMicMode =
            entries.firstOrNull { it.key == raw } ?: PHONE_MIC
    }
}

/**
 * Mesin Speech-to-Text (pengenal suara) yang digunakan selama Mode Telepon berlangsung.
 */
enum class CallSttMode(
    val key: String,
    val label: String,
    val description: String
) {
    SYSTEM_SPEECH(
        key = "system",
        label = "Bawaan HP",
        description = "Menggunakan SpeechRecognizer bawaan Android (gratis, optimal saat layar menyala)."
    ),
    CLOUD_WHISPER(
        key = "cloud_whisper",
        label = "Cloud STT (Whisper)",
        description = "Merekam via AudioRecord + VAD lalu kirim ke endpoint /audio/transcriptions (tetap jalan saat layar mati)."
    );

    companion object {
        fun fromKey(raw: String?): CallSttMode =
            entries.firstOrNull { it.key == raw } ?: SYSTEM_SPEECH
    }
}

/**
 * Snapshot state perekaman/STT real-time untuk ditampilkan di [com.ecosystemku.assistant.ui.asisten.RemCallScreen].
 */
data class CallListeningSnapshot(
    val micRms: Float = 0f,
    val isListening: Boolean = false,
    val isTranscribing: Boolean = false,
    val liveTranscript: String = "",
    val pendingTurnTranscript: String = "",
    val pendingTurnWaitMs: Long = 0L,
    val speechError: String? = null,
    val handsFreeBargeInEnabled: Boolean = true,
    val elapsedSeconds: Int = 0,
    val isBackgroundServiceRunning: Boolean = false
)
