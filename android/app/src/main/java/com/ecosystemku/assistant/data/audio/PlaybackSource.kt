package com.ecosystemku.assistant.data.audio

import com.ecosystemku.assistant.data.local.DocumentChunk
import java.io.File

sealed interface PlaybackSource {
    val sourceId: String
    val title: String

    data class Document(
        val storageFilename: String,
        override val title: String,
        val extension: String,
        val chunks: List<DocumentChunk>,
        val initialChunkIndex: Int = 0,
        val initialSentenceIndex: Int = 0
    ) : PlaybackSource {
        override val sourceId: String get() = storageFilename
    }

    /**
     * Memutar daftar lagu/audio lokal perangkat melalui [ExoPlayer] di [RemMediaPlaybackService].
     */
    data class AudioPlaylist(
        override val sourceId: String,
        override val title: String,
        val tracks: List<LocalMusicTrack>,
        val startIndex: Int = 0,
        val shuffleEnabled: Boolean = false
    ) : PlaybackSource

    data class AudioFile(
        override val sourceId: String,
        override val title: String,
        val artist: String = "",
        val file: File
    ) : PlaybackSource
}

enum class SleepTimerPreset(val label: String, val durationMs: Long?) {
    OFF("Mati", null),
    MIN_15("15 menit", 15L * 60L * 1000L),
    MIN_30("30 menit", 30L * 60L * 1000L),
    MIN_45("45 menit", 45L * 60L * 1000L),
    MIN_60("60 menit", 60L * 60L * 1000L),
    END_OF_SECTION("Akhir bagian ini", -1L)
}

data class ListeningPlayerState(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isMusicMode: Boolean = false,
    val storageFilename: String = "",
    val documentTitle: String = "",
    val documentExtension: String = "",
    val artistName: String = "",
    val albumArtUri: String? = null,
    val activeContentUri: String = "",
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
    val sectionTitle: String = "",
    val sectionTitles: List<String> = emptyList(),
    val currentSectionIndex: Int = 0,
    val totalSections: Int = 0,
    val currentSentenceIndex: Int = 0,
    val totalSentencesInSection: Int = 0,
    val currentSentenceText: String = "",
    val playbackSpeed: Float = 1.0f,
    val elapsedInSectionMs: Long = 0L,
    val totalSectionDurationMs: Long = 0L,
    val remainingDocumentMs: Long = 0L,
    val sleepTimerPreset: SleepTimerPreset = SleepTimerPreset.OFF,
    val sleepTimerRemainingMs: Long = 0L,
    val audioOutputLabel: String = "Speaker",
    val isBluetoothOutput: Boolean = false,
    val errorMessage: String? = null
)

object DocumentBookPlayerHelpers {
    val SUPPORTED_SPEEDS = listOf(0.8f, 1.0f, 1.2f, 1.5f)

    fun resolvePreviousTarget(chunkIndex: Int, sentenceIndex: Int): Pair<Int, Int> {
        val safeChunk = chunkIndex.coerceAtLeast(0)
        val safeSentence = sentenceIndex.coerceAtLeast(0)
        return when {
            safeSentence >= 2 -> safeChunk to 0
            safeChunk > 0 -> (safeChunk - 1) to 0
            else -> 0 to 0
        }
    }

    fun resolveNextTarget(chunkIndex: Int, totalChunks: Int): Pair<Int, Int>? {
        if (totalChunks <= 0) return null
        val next = chunkIndex + 1
        return if (next < totalChunks) next to 0 else null
    }

    fun resolveSentencePositionFromFraction(
        totalSentences: Int,
        fraction: Float
    ): Int {
        if (totalSentences <= 1) return 0
        val clamped = fraction.coerceIn(0f, 1f)
        return (clamped * (totalSentences - 1)).toInt().coerceIn(0, totalSentences - 1)
    }

    fun nextSpeedPreset(currentSpeed: Float): Float {
        val idx = SUPPORTED_SPEEDS.indexOfFirst { kotlin.math.abs(it - currentSpeed) < 0.05f }
        return if (idx < 0) 1.0f else SUPPORTED_SPEEDS[(idx + 1) % SUPPORTED_SPEEDS.size]
    }

    fun computeElapsedMsForSection(
        section: PlannedSection?,
        sentenceIndex: Int,
        speed: Float
    ): Pair<Long, Long> {
        if (section == null || section.sentences.isEmpty()) return 0L to 0L
        val safeSent = sentenceIndex.coerceIn(0, section.sentences.size)
        val elapsedChars = section.sentences.take(safeSent).sumOf { it.length }
        val elapsedMs = DocumentSpeechPlanner.estimateDurationMs(elapsedChars, speed)
        val totalMs = DocumentSpeechPlanner.estimateDurationMs(section.totalChars, speed)
        return elapsedMs.coerceAtMost(totalMs) to totalMs
    }

    fun computeSleepTimerTick(
        preset: SleepTimerPreset,
        remainingMs: Long,
        deltaMs: Long
    ): Pair<Long, Boolean> {
        val duration = preset.durationMs ?: return 0L to false
        if (duration <= 0L) return 0L to false
        val next = (remainingMs - deltaMs.coerceAtLeast(0L)).coerceAtLeast(0L)
        return next to (next == 0L)
    }

    // Nilai literal AudioManager.AUDIOFOCUS_* agar tetap dapat diuji di unit test JVM murni.
    private const val FOCUS_GAIN = 1
    private const val FOCUS_LOSS = -1
    private const val FOCUS_LOSS_TRANSIENT = -2
    private const val FOCUS_LOSS_TRANSIENT_CAN_DUCK = -3

    const val MAX_ZERO_WRITES = 200
    const val MAX_TRACK_RECREATIONS = 3
    const val ARTWORK_MAX_DIM_PX = 256

    fun resolveAudioFocusAction(
        focusChange: Int,
        isPlaying: Boolean,
        pausedByTransientFocusLoss: Boolean
    ): BookAudioFocusAction {
        return when (focusChange) {
            FOCUS_LOSS -> if (isPlaying) BookAudioFocusAction.PAUSE_PERMANENT else BookAudioFocusAction.NONE
            FOCUS_LOSS_TRANSIENT,
            FOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (isPlaying) BookAudioFocusAction.PAUSE_TRANSIENT else BookAudioFocusAction.NONE
            }
            FOCUS_GAIN -> {
                if (!isPlaying && pausedByTransientFocusLoss) {
                    BookAudioFocusAction.RESUME_FROM_TRANSIENT
                } else {
                    BookAudioFocusAction.NONE
                }
            }
            else -> BookAudioFocusAction.NONE
        }
    }

    fun isZeroWriteLimitExceeded(zeroWrites: Int): Boolean = zeroWrites > MAX_ZERO_WRITES

    fun computeArtworkInSampleSize(width: Int, height: Int, maxDim: Int = ARTWORK_MAX_DIM_PX): Int {
        var inSampleSize = 1
        val longest = maxOf(width, height)
        if (longest > maxDim && maxDim > 0) {
            var half = longest / 2
            while (half / inSampleSize >= maxDim) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}

enum class BookAudioFocusAction {
    NONE,
    PAUSE_PERMANENT,
    PAUSE_TRANSIENT,
    RESUME_FROM_TRANSIENT
}
