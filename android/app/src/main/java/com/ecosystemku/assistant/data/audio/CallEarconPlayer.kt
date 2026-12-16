package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import androidx.annotation.RawRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class WavPcmData(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val pcmBytes: ByteArray
) {
    val durationMs: Long
        get() {
            val bytesPerSecond = sampleRate.toLong() * channels.toLong() * (bitsPerSample / 8L)
            if (bytesPerSecond <= 0L || pcmBytes.isEmpty()) return 0L
            return ((pcmBytes.size.toLong() * 1_000L) / bytesPerSecond).coerceAtLeast(1L)
        }
}

internal object WavPcmParser {
    fun parse(bytes: ByteArray): WavPcmData? {
        if (bytes.size < 44) return null
        if (ascii4(bytes, 0) != "RIFF" || ascii4(bytes, 8) != "WAVE") return null

        var audioFormat = -1
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataOffset = -1
        var dataSize = 0

        var offset = 12
        while (offset + 8 <= bytes.size) {
            val chunkId = ascii4(bytes, offset)
            val chunkSize = readLeInt(bytes, offset + 4)
            if (chunkSize < 0) return null
            val payloadStart = offset + 8
            val available = (bytes.size - payloadStart).coerceAtLeast(0)
            val safeSize = chunkSize.coerceAtMost(available)

            when (chunkId) {
                "fmt " -> {
                    if (safeSize >= 16) {
                        audioFormat = readLeShort(bytes, payloadStart)
                        channels = readLeShort(bytes, payloadStart + 2)
                        sampleRate = readLeInt(bytes, payloadStart + 4)
                        bitsPerSample = readLeShort(bytes, payloadStart + 14)
                    }
                }
                "data" -> {
                    dataOffset = payloadStart
                    dataSize = safeSize
                    break
                }
            }

            // Chunks in RIFF are word-aligned (padded to even byte boundary)
            val paddedSize = chunkSize + (chunkSize and 1)
            val nextOffset = payloadStart + paddedSize
            if (nextOffset <= offset) break
            offset = nextOffset
        }

        if (audioFormat != 1 || channels !in 1..2 || sampleRate <= 0 || bitsPerSample != 16) {
            return null
        }
        if (dataOffset < 0 || dataSize <= 0 || dataOffset + dataSize > bytes.size) {
            return null
        }
        return WavPcmData(
            sampleRate = sampleRate,
            channels = channels,
            bitsPerSample = bitsPerSample,
            pcmBytes = bytes.copyOfRange(dataOffset, dataOffset + dataSize)
        )
    }

    /**
     * Mengonversi PCM 16-bit menjadi mono serta menormalkan puncak amplitudo agar tetap terdengar
     * jelas melalui rute Bluetooth SCO/voice call maupun speaker, sambil menghindari phase-cancellation
     * bila kanal kiri-kanan berlawanan fasa.
     */
    fun prepareMonoPcm16(wav: WavPcmData, targetPeakFraction: Float): ByteArray {
        val bytesPerFrame = wav.channels * 2
        if (wav.bitsPerSample != 16 || wav.channels !in 1..2 || bytesPerFrame <= 0) {
            return ByteArray(0)
        }
        val frameCount = wav.pcmBytes.size / bytesPerFrame
        if (frameCount <= 0) return ByteArray(0)

        val mono = FloatArray(frameCount)
        if (wav.channels == 1) {
            for (i in 0 until frameCount) {
                mono[i] = readSignedLeShort(wav.pcmBytes, i * 2).toFloat()
            }
        } else {
            val left = FloatArray(frameCount)
            val right = FloatArray(frameCount)
            val sum = FloatArray(frameCount)
            var leftPeak = 0f
            var rightPeak = 0f
            var sumPeak = 0f
            for (i in 0 until frameCount) {
                val base = i * 4
                val l = readSignedLeShort(wav.pcmBytes, base).toFloat()
                val r = readSignedLeShort(wav.pcmBytes, base + 2).toFloat()
                val m = (l + r) * 0.5f
                left[i] = l
                right[i] = r
                sum[i] = m
                leftPeak = maxOf(leftPeak, abs(l))
                rightPeak = maxOf(rightPeak, abs(r))
                sumPeak = maxOf(sumPeak, abs(m))
            }
            val chosen = if (sumPeak < maxOf(leftPeak, rightPeak) * 0.65f) {
                if (leftPeak >= rightPeak) left else right
            } else {
                sum
            }
            chosen.copyInto(mono)
        }

        var maxAbs = 0f
        for (sample in mono) {
            val a = abs(sample)
            if (a > maxAbs) maxAbs = a
        }

        val scale = if (maxAbs > 1f) {
            (32_767f * targetPeakFraction.coerceIn(0.05f, 0.95f)) / maxAbs
        } else {
            1f
        }

        val out = ByteArray(frameCount * 2)
        for (i in 0 until frameCount) {
            val v = (mono[i] * scale).roundToInt().coerceIn(-32_767, 32_767)
            val byteIdx = i * 2
            out[byteIdx] = (v and 0xFF).toByte()
            out[byteIdx + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun ascii4(bytes: ByteArray, offset: Int): String {
        if (offset + 4 > bytes.size) return ""
        return String(bytes, offset, 4, Charsets.US_ASCII)
    }

    private fun readLeShort(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readSignedLeShort(bytes: ByteArray, offset: Int): Short {
        return (((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            (bytes[offset].toInt() and 0xFF)).toShort()
    }

    private fun readLeInt(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }
}

private data class PreparedEarconPcm(
    val sampleRate: Int,
    val monoPcmBytes: ByteArray,
    val durationMs: Long
)

/**
 * Pemutar earcon WAV singkat untuk isyarat giliran bicara Mode Telepon
 * (aset `res/raw/call_start_listening.wav` dari Mycroft / OpenVoiceOS, Apache 2.0).
 * Menggunakan [AudioTrack.MODE_STREAM] mono + `CONTENT_TYPE_SPEECH` agar identik dengan jalur
 * audio PCM TTS di Bluetooth SCO/Speaker tanpa memengaruhi status `isSpeaking` atau `mouthLevel`.
 */
internal object CallEarconPlayer {
    private const val TAG = "CallEarconPlayer"
    private const val COMMUNICATION_PEAK_FRACTION = 0.85f
    private const val MEDIA_PEAK_FRACTION = 0.55f
    private const val TRAILING_SILENCE_MS = 160L
    private const val POST_DRAIN_GUARD_MS = 90L
    private const val STREAM_CHUNK_BYTES = 4096
    private val wavCache = ConcurrentHashMap<Int, WavPcmData>()
    private val monoCache = ConcurrentHashMap<Pair<Int, Boolean>, PreparedEarconPcm>()

    suspend fun playWavResource(
        context: Context,
        @RawRes rawResId: Int,
        useCommunicationUsage: Boolean
    ) = withContext(Dispatchers.IO) {
        val prepared = monoCache[rawResId to useCommunicationUsage] ?: run {
            val wav = wavCache[rawResId] ?: run {
                val bytes = runCatching {
                    context.resources.openRawResource(rawResId).use { it.readBytes() }
                }.onFailure { err ->
                    Log.w(TAG, "Failed reading raw earcon resource", err)
                }.getOrNull() ?: return@withContext
                val parsed = WavPcmParser.parse(bytes)
                if (parsed == null) {
                    Log.w(TAG, "Failed parsing earcon WAV header")
                    return@withContext
                }
                wavCache.putIfAbsent(rawResId, parsed)
                parsed
            }
            val peakFraction = if (useCommunicationUsage) {
                COMMUNICATION_PEAK_FRACTION
            } else {
                MEDIA_PEAK_FRACTION
            }
            val monoBytes = WavPcmParser.prepareMonoPcm16(wav, targetPeakFraction = peakFraction)
            if (monoBytes.isEmpty()) return@withContext
            val entry = PreparedEarconPcm(
                sampleRate = wav.sampleRate,
                monoPcmBytes = monoBytes,
                durationMs = wav.durationMs
            )
            monoCache.putIfAbsent(rawResId to useCommunicationUsage, entry)
            entry
        }

        val usage = if (useCommunicationUsage) {
            PlatformAudioAttributes.USAGE_VOICE_COMMUNICATION
        } else {
            PlatformAudioAttributes.USAGE_MEDIA
        }
        val minBytes = AudioTrack.getMinBufferSize(
            prepared.sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        val bufferBytes = maxOf(minBytes, 8192)
        val attrs = PlatformAudioAttributes.Builder()
            .setContentType(PlatformAudioAttributes.CONTENT_TYPE_SPEECH)
            .setUsage(usage)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setSampleRate(prepared.sampleRate)
            .build()

        var track: AudioTrack? = null
        try {
            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            if (audioTrack.state != AudioTrack.STATE_INITIALIZED) {
                Log.w(TAG, "Earcon AudioTrack failed initialization (state=${audioTrack.state})")
                runCatching { audioTrack.release() }
                return@withContext
            }
            track = audioTrack
            audioTrack.play()

            var offset = 0
            while (offset < prepared.monoPcmBytes.size && currentCoroutineContext().isActive) {
                val chunk = minOf(STREAM_CHUNK_BYTES, prepared.monoPcmBytes.size - offset)
                val written = audioTrack.write(
                    prepared.monoPcmBytes,
                    offset,
                    chunk,
                    AudioTrack.WRITE_BLOCKING
                )
                if (written <= 0) {
                    Log.w(TAG, "Earcon AudioTrack.write returned $written")
                    return@withContext
                }
                offset += written
            }

            val trailingBytesCount = (((prepared.sampleRate.toLong() * 2L * TRAILING_SILENCE_MS) / 1_000L).toInt())
                .coerceAtLeast(0) and 0x7FFFFFFE
            if (trailingBytesCount > 0 && currentCoroutineContext().isActive) {
                val silence = ByteArray(STREAM_CHUNK_BYTES)
                var remaining = trailingBytesCount
                while (remaining > 0 && currentCoroutineContext().isActive) {
                    val chunk = minOf(STREAM_CHUNK_BYTES, remaining)
                    val written = audioTrack.write(silence, 0, chunk, AudioTrack.WRITE_BLOCKING)
                    if (written <= 0) break
                    remaining -= written
                }
            }

            val totalSoundFrames = (prepared.monoPcmBytes.size / 2).toLong()
            val deadlineMs = System.currentTimeMillis() + prepared.durationMs + 700L
            while (currentCoroutineContext().isActive &&
                (audioTrack.playbackHeadPosition.toLong() and 0xFFFF_FFFFL) < totalSoundFrames &&
                System.currentTimeMillis() < deadlineMs
            ) {
                delay(25L)
            }
            if (currentCoroutineContext().isActive) {
                delay(POST_DRAIN_GUARD_MS)
            }
        } catch (err: Throwable) {
            if (err is CancellationException) throw err
            Log.w(TAG, "Failed playing call earcon", err)
        } finally {
            track?.let { t ->
                val canceled = !currentCoroutineContext().isActive
                runCatching {
                    if (canceled && t.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        t.pause()
                        t.flush()
                    }
                    t.stop()
                }
                runCatching { t.release() }
            }
        }
    }
}
