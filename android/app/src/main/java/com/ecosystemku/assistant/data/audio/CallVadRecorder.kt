package com.ecosystemku.assistant.data.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * Helper murni untuk state machine Voice Activity Detection (VAD) perekaman Mode Telepon.
 */
object CallVadStateHelpers {
    const val SAMPLE_RATE_HZ = 16_000
    const val FRAME_SAMPLES = 320 // 20 ms @ 16 kHz
    const val FRAME_DURATION_MS = 20L
    const val CALIBRATION_MS = 240L
    const val PRE_ROLL_FRAMES = 18 // ~360 ms pre-roll sebelum onset terdeteksi
    const val ONSET_FRAMES_REQUIRED = 4 // 80 ms bicara aktif
    const val TRAILING_SILENCE_MS = 1_100L
    const val MIN_SPEECH_MS = 240L
    const val MAX_UTTERANCE_MS = 25_000L

    fun computeSpeechThreshold(noiseFloor: Float): Float {
        val safeFloor = noiseFloor.coerceIn(0.004f, 0.06f)
        return maxOf(0.028f, safeFloor * 2.3f)
    }

    fun normalizeUiRms(rms: Float): Float =
        ((rms - 0.005f) / 0.22f).coerceIn(0f, 1f)
}

/**
 * Merekam satu giliran bicara pengguna (16 kHz PCM16 mono) menggunakan `AudioRecord` + VAD lokal
 * sehingga tetap berjalan andal di dalam Foreground Service saat layar HP mati atau terkunci.
 */
object CallVadRecorder {

    suspend fun recordNextUtterance(
        context: Context,
        preferredInputDevice: AudioDeviceInfo? = null,
        onRmsLevel: (Float) -> Unit = {},
        onSpeechStarted: () -> Unit = {}
    ): Result<ShortArray> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext Result.failure(SecurityException("Izin mikrofon belum diberikan"))
        }

        val minBufBytes = AudioRecord.getMinBufferSize(
            CallVadStateHelpers.SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(CallVadStateHelpers.FRAME_SAMPLES * 4)

        var record: AudioRecord? = null
        var aec: AcousticEchoCanceler? = null
        var ns: NoiseSuppressor? = null

        try {
            val audioRecord = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    CallVadStateHelpers.SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBufBytes * 2
                )
            }.getOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Gagal menginisialisasi AudioRecord"))

            if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { audioRecord.release() }
                return@withContext Result.failure(IllegalStateException("AudioRecord gagal diinisialisasi"))
            }
            record = audioRecord

            if (preferredInputDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching { audioRecord.preferredDevice = preferredInputDevice }
            }

            val sessionId = audioRecord.audioSessionId
            if (AcousticEchoCanceler.isAvailable()) {
                aec = runCatching {
                    AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
                }.getOrNull()
            }
            if (NoiseSuppressor.isAvailable()) {
                ns = runCatching {
                    NoiseSuppressor.create(sessionId)?.apply { enabled = true }
                }.getOrNull()
            }

            audioRecord.startRecording()

            val frame = ShortArray(CallVadStateHelpers.FRAME_SAMPLES)
            val preRoll = ArrayDeque<ShortArray>(CallVadStateHelpers.PRE_ROLL_FRAMES + 1)
            val captured = ArrayList<Short>(CallVadStateHelpers.SAMPLE_RATE_HZ * 6)

            var elapsedMs = 0L
            var noiseFloor = 0.012f
            var speechActive = false
            var onsetCount = 0
            var speechDurationMs = 0L
            var silenceAfterSpeechMs = 0L

            while (currentCoroutineContext().isActive) {
                val read = audioRecord.read(frame, 0, frame.size)
                if (read < 0) {
                    return@withContext Result.failure(IllegalStateException("AudioRecord error ($read)"))
                }
                if (read == 0) {
                    delay(CallVadStateHelpers.FRAME_DURATION_MS)
                    elapsedMs += CallVadStateHelpers.FRAME_DURATION_MS
                    continue
                }

                val frameMs = (read * 1000L) / CallVadStateHelpers.SAMPLE_RATE_HZ
                elapsedMs += frameMs
                val rms = CallBargeInVadHelpers.computePcm16Rms(frame, read)
                onRmsLevel(CallVadStateHelpers.normalizeUiRms(rms))

                val copy = frame.copyOf(read)
                if (!speechActive) {
                    if (preRoll.size >= CallVadStateHelpers.PRE_ROLL_FRAMES) {
                        preRoll.removeFirst()
                    }
                    preRoll.addLast(copy)

                    if (elapsedMs <= CallVadStateHelpers.CALIBRATION_MS) {
                        noiseFloor = noiseFloor * 0.85f + rms * 0.15f
                        continue
                    }

                    val threshold = CallVadStateHelpers.computeSpeechThreshold(noiseFloor)
                    if (rms >= threshold) {
                        onsetCount++
                        if (onsetCount >= CallVadStateHelpers.ONSET_FRAMES_REQUIRED) {
                            speechActive = true
                            onSpeechStarted()
                            for (buffered in preRoll) {
                                for (s in buffered) captured.add(s)
                            }
                            preRoll.clear()
                            speechDurationMs = onsetCount * frameMs
                            silenceAfterSpeechMs = 0L
                        }
                    } else {
                        onsetCount = 0
                        noiseFloor = noiseFloor * 0.96f + rms * 0.04f
                    }
                } else {
                    for (s in copy) captured.add(s)
                    speechDurationMs += frameMs

                    val threshold = CallVadStateHelpers.computeSpeechThreshold(noiseFloor) * 0.85f
                    if (rms >= threshold) {
                        silenceAfterSpeechMs = 0L
                    } else {
                        silenceAfterSpeechMs += frameMs
                    }

                    if (silenceAfterSpeechMs >= CallVadStateHelpers.TRAILING_SILENCE_MS ||
                        speechDurationMs >= CallVadStateHelpers.MAX_UTTERANCE_MS
                    ) {
                        break
                    }
                }
            }

            if (!currentCoroutineContext().isActive) {
                throw CancellationException("Perekaman dibatalkan")
            }

            onRmsLevel(0f)
            if (speechDurationMs < CallVadStateHelpers.MIN_SPEECH_MS || captured.isEmpty()) {
                return@withContext Result.success(ShortArray(0))
            }
            val result = ShortArray(captured.size) { idx -> captured[idx] }
            Result.success(result)
        } catch (ce: CancellationException) {
            onRmsLevel(0f)
            throw ce
        } catch (t: Throwable) {
            onRmsLevel(0f)
            Result.failure(t)
        } finally {
            runCatching { ns?.release() }
            runCatching { aec?.release() }
            runCatching {
                record?.let { r ->
                    if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        r.stop()
                    }
                    r.release()
                }
            }
        }
    }
}
