package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import androidx.annotation.RawRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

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

    private fun ascii4(bytes: ByteArray, offset: Int): String {
        if (offset + 4 > bytes.size) return ""
        return String(bytes, offset, 4, Charsets.US_ASCII)
    }

    private fun readLeShort(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readLeInt(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }
}

/**
 * Pemutar earcon WAV singkat untuk isyarat giliran bicara Mode Telepon
 * (aset `res/raw/call_start_listening.wav` dari Mycroft / OpenVoiceOS, Apache 2.0).
 * Menggunakan [AudioTrack.MODE_STATIC] agar mengikuti rute komunikasi/SCO aktif
 * tanpa memengaruhi status `isSpeaking` atau `mouthLevel` TTS.
 */
internal object CallEarconPlayer {
    private const val TAG = "CallEarconPlayer"
    private const val TAIL_GUARD_MS = 70L
    private val wavCache = ConcurrentHashMap<Int, WavPcmData>()

    suspend fun playWavResource(
        context: Context,
        @RawRes rawResId: Int,
        useCommunicationUsage: Boolean
    ) = withContext(Dispatchers.IO) {
        val wav = wavCache.getOrPut(rawResId) {
            val bytes = runCatching {
                context.resources.openRawResource(rawResId).use { it.readBytes() }
            }.getOrNull() ?: return@withContext
            WavPcmParser.parse(bytes) ?: return@withContext
        }
        if (wav.pcmBytes.isEmpty()) return@withContext

        val channelMask = if (wav.channels == 1) {
            AudioFormat.CHANNEL_OUT_MONO
        } else {
            AudioFormat.CHANNEL_OUT_STEREO
        }
        val usage = if (useCommunicationUsage) {
            PlatformAudioAttributes.USAGE_VOICE_COMMUNICATION
        } else {
            PlatformAudioAttributes.USAGE_MEDIA
        }
        val attrs = PlatformAudioAttributes.Builder()
            .setContentType(PlatformAudioAttributes.CONTENT_TYPE_SONIFICATION)
            .setUsage(usage)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(channelMask)
            .setSampleRate(wav.sampleRate)
            .build()

        var track: AudioTrack? = null
        try {
            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(wav.pcmBytes.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            if (audioTrack.state != AudioTrack.STATE_INITIALIZED) {
                runCatching { audioTrack.release() }
                return@withContext
            }
            track = audioTrack
            val written = audioTrack.write(wav.pcmBytes, 0, wav.pcmBytes.size)
            if (written <= 0) return@withContext
            audioTrack.play()
            delay(wav.durationMs + TAIL_GUARD_MS)
        } catch (err: Throwable) {
            if (err is kotlinx.coroutines.CancellationException) throw err
            Log.w(TAG, "Failed playing call earcon", err)
        } finally {
            track?.let { t ->
                runCatching {
                    if (t.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        t.pause()
                    }
                    t.flush()
                    t.stop()
                }
                runCatching { t.release() }
            }
        }
    }
}
