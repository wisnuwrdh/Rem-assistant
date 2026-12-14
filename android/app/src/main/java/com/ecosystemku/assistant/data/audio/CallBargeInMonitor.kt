package com.ecosystemku.assistant.data.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

object CallBargeInVadHelpers {
    const val SAMPLE_RATE_HZ = 16_000
    const val FRAME_SAMPLES = 320 // 20 ms @ 16 kHz
    const val STARTUP_GRACE_MS = 420L
    const val FRAME_DURATION_MS = 20L

    fun computePcm16Rms(samples: ShortArray, count: Int): Float {
        if (samples.isEmpty() || count <= 0) return 0f
        val safeCount = count.coerceAtMost(samples.size)
        var sumSq = 0.0
        for (i in 0 until safeCount) {
            val norm = samples[i].toDouble() / 32768.0
            sumSq += norm * norm
        }
        return sqrt(sumSq / safeCount).toFloat().coerceIn(0f, 1f)
    }

    fun computeEffectiveThreshold(
        route: CallAudioRoute,
        isRemVocalizing: Boolean,
        remMouthLevel: Float,
        noiseFloor: Float
    ): Float {
        val safeFloor = noiseFloor.coerceIn(0.005f, 0.08f)
        val safeMouth = remMouthLevel.coerceIn(0f, 1f)
        return when {
            !isRemVocalizing -> maxOf(0.042f, safeFloor * 2.4f)
            route == CallAudioRoute.SPEAKER -> maxOf(0.115f, safeFloor * 2.9f + safeMouth * 0.14f)
            route == CallAudioRoute.EARPIECE -> maxOf(0.065f, safeFloor * 2.5f + safeMouth * 0.06f)
            else -> maxOf(0.048f, safeFloor * 2.4f + safeMouth * 0.02f)
        }
    }

    fun requiredConsecutiveFrames(route: CallAudioRoute, isRemVocalizing: Boolean): Int {
        return when {
            !isRemVocalizing -> 10 // 200 ms
            route == CallAudioRoute.SPEAKER -> 16 // 320 ms untuk menahan gema singkat
            else -> 11 // 220 ms pada TWS / Headset / Earpiece
        }
    }

    fun buildInterruptedAssistantContent(spokenText: String): String {
        val clean = spokenText.trim()
            .removeSuffix("...")
            .removeSuffix("…")
            .trimEnd('.', ' ')
        if (clean.isEmpty()) return ""
        return "$clean… [disela]"
    }
}

/**
 * Pemantau suara hands-free saat Rem sedang berpikir atau berbicara di Mode Telepon.
 * Hanya aktif saat `SpeechRecognizer` tidak sedang berjalan agar mikrofon tidak pernah berebut,
 * memakai `VOICE_COMMUNICATION` + `AcousticEchoCanceler` bila tersedia, lalu melepas `AudioRecord`
 * sepenuhnya sebelum memicu callback [onBargeInDetected].
 */
object CallBargeInMonitor {
    private const val TAG = "CallBargeInMonitor"

    suspend fun monitorUntilBargeIn(
        context: Context,
        routeProvider: () -> CallAudioRoute,
        isRemVocalizingProvider: () -> Boolean,
        remMouthLevelProvider: () -> Float,
        onBargeInDetected: suspend () -> Unit
    ) = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext
        }

        val minBufBytes = AudioRecord.getMinBufferSize(
            CallBargeInVadHelpers.SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(CallBargeInVadHelpers.FRAME_SAMPLES * 4)

        var record: AudioRecord? = null
        var aec: AcousticEchoCanceler? = null
        var ns: NoiseSuppressor? = null
        var triggered = false

        try {
            val audioRecord = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    CallBargeInVadHelpers.SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBufBytes * 2
                )
            }.getOrNull() ?: return@withContext

            if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { audioRecord.release() }
                return@withContext
            }
            record = audioRecord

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
            val frame = ShortArray(CallBargeInVadHelpers.FRAME_SAMPLES)
            var noiseFloor = 0.015f
            var activeSpeechFrames = 0
            var silentGapFrames = 0
            var elapsedMs = 0L

            while (currentCoroutineContext().isActive) {
                val read = audioRecord.read(frame, 0, frame.size)
                if (read < 0) break
                if (read == 0) {
                    delay(CallBargeInVadHelpers.FRAME_DURATION_MS)
                    elapsedMs += CallBargeInVadHelpers.FRAME_DURATION_MS
                    continue
                }
                elapsedMs += (read * 1000L) / CallBargeInVadHelpers.SAMPLE_RATE_HZ
                val rms = CallBargeInVadHelpers.computePcm16Rms(frame, read)

                if (elapsedMs < CallBargeInVadHelpers.STARTUP_GRACE_MS) {
                    noiseFloor = noiseFloor * 0.85f + rms * 0.15f
                    continue
                }

                val route = routeProvider()
                val vocalizing = isRemVocalizingProvider()
                val mouth = remMouthLevelProvider()
                val threshold = CallBargeInVadHelpers.computeEffectiveThreshold(
                    route = route,
                    isRemVocalizing = vocalizing,
                    remMouthLevel = mouth,
                    noiseFloor = noiseFloor
                )

                if (rms >= threshold) {
                    activeSpeechFrames++
                    silentGapFrames = 0
                    val requiredFrames = CallBargeInVadHelpers.requiredConsecutiveFrames(route, vocalizing)
                    if (activeSpeechFrames >= requiredFrames) {
                        triggered = true
                        break
                    }
                } else {
                    noiseFloor = noiseFloor * 0.94f + rms * 0.06f
                    if (activeSpeechFrames > 0) {
                        silentGapFrames++
                        if (silentGapFrames > 2) {
                            activeSpeechFrames = 0
                            silentGapFrames = 0
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Hands-free barge-in monitor stopped: ${t.message}")
        } finally {
            runCatching { aec?.release() }
            runCatching { ns?.release() }
            runCatching {
                if (record?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    record.stop()
                }
            }
            runCatching { record?.release() }
        }

        if (triggered && currentCoroutineContext().isActive) {
            delay(55L)
            onBargeInDetected()
        }
    }
}
