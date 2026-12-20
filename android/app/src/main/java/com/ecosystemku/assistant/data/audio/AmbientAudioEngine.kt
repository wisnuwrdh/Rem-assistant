package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.util.Log
import java.io.File
import java.io.FileInputStream
import kotlin.random.Random

/**
 * Mesin pemutar ambient multi-layer khusus foreground.
 * - Menggunakan MediaPlayer lazy hanya untuk kanal dengan volume > 0f.
 * - Kanal `brown_noise` menggunakan AudioTrack MODE_STATIC ber-loop halus (0 KB aset).
 * - Tidak meminta audio focus eksklusif agar tidak mematikan TTS Rem atau musik lokal.
 */
class AmbientAudioEngine(
    private val context: Context
) {
    private val mediaPlayers = mutableMapOf<String, MediaPlayer>()
    private var loadedCustomPath: String? = null
    private var brownNoiseTrack: AudioTrack? = null

    private val audioAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }

    fun updateState(
        active: Boolean,
        volumes: Map<String, Float>,
        customMusicFile: File?,
        gainMultiplier: Float
    ) {
        val safeGain = gainMultiplier.coerceIn(0f, 1f)
        if (!active) {
            releaseAll()
            return
        }

        val cleanVolumes = AmbientStateCodec.sanitizeVolumes(volumes)

        // Release players for channels whose volume dropped to 0
        val toRemove = mediaPlayers.keys.filter { id ->
            (cleanVolumes[id] ?: 0f) <= 0.005f
        }
        toRemove.forEach { releaseMediaPlayer(it) }

        val customVol = cleanVolumes[AmbientChannel.CUSTOM_MUSIC.id] ?: 0f
        if (customVol <= 0.005f || customMusicFile == null || !customMusicFile.exists()) {
            releaseMediaPlayer(AmbientChannel.CUSTOM_MUSIC.id)
            loadedCustomPath = null
        } else if (loadedCustomPath != customMusicFile.absolutePath) {
            releaseMediaPlayer(AmbientChannel.CUSTOM_MUSIC.id)
            loadedCustomPath = null
        }

        // Update / lazily start bundled asset channels
        AmbientChannel.entries.forEach { channel ->
            val rawVol = cleanVolumes[channel.id] ?: 0f
            if (rawVol <= 0.005f) return@forEach
            val finalVol = (rawVol * safeGain).coerceIn(0f, 1f)

            when (channel.kind) {
                AmbientChannelKind.BUNDLED_ASSET -> {
                    val assetPath = channel.assetPath ?: return@forEach
                    val mp = mediaPlayers[channel.id] ?: createAssetPlayer(assetPath)?.also {
                        mediaPlayers[channel.id] = it
                    }
                    if (mp != null) {
                        runCatching {
                            mp.setVolume(finalVol, finalVol)
                            if (!mp.isPlaying) mp.start()
                        }.onFailure {
                            Log.w(TAG, "Failed playing ambient asset ${channel.id}: ${it.message}")
                            releaseMediaPlayer(channel.id)
                        }
                    }
                }

                AmbientChannelKind.CUSTOM_FILE -> {
                    val file = customMusicFile ?: return@forEach
                    if (!file.exists()) return@forEach
                    val mp = mediaPlayers[channel.id] ?: createFilePlayer(file)?.also {
                        mediaPlayers[channel.id] = it
                        loadedCustomPath = file.absolutePath
                    }
                    if (mp != null) {
                        runCatching {
                            mp.setVolume(finalVol, finalVol)
                            if (!mp.isPlaying) mp.start()
                        }.onFailure {
                            Log.w(TAG, "Failed playing custom ambient music: ${it.message}")
                            releaseMediaPlayer(channel.id)
                            loadedCustomPath = null
                        }
                    }
                }

                AmbientChannelKind.PROCEDURAL_BROWN_NOISE -> {
                    val track = brownNoiseTrack ?: createBrownNoiseTrack()?.also {
                        brownNoiseTrack = it
                    }
                    if (track != null) {
                        runCatching {
                            track.setVolume(finalVol)
                            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                                track.play()
                            }
                        }.onFailure {
                            Log.w(TAG, "Failed playing brown noise: ${it.message}")
                            releaseBrownNoise()
                        }
                    }
                }
            }
        }

        if ((cleanVolumes[AmbientChannel.BROWN_NOISE.id] ?: 0f) <= 0.005f) {
            releaseBrownNoise()
        }
    }

    fun releaseAll() {
        val keys = mediaPlayers.keys.toList()
        keys.forEach { releaseMediaPlayer(it) }
        loadedCustomPath = null
        releaseBrownNoise()
    }

    private fun releaseMediaPlayer(id: String) {
        val mp = mediaPlayers.remove(id) ?: return
        runCatching {
            if (mp.isPlaying) mp.stop()
        }
        runCatching { mp.release() }
    }

    private fun releaseBrownNoise() {
        val track = brownNoiseTrack ?: return
        brownNoiseTrack = null
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
        }
        runCatching { track.release() }
    }

    private fun createAssetPlayer(assetPath: String): MediaPlayer? = runCatching {
        context.assets.openFd(assetPath).use { afd ->
            MediaPlayer().apply {
                setAudioAttributes(audioAttributes)
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                isLooping = true
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "MediaPlayer error for $assetPath: what=$what extra=$extra")
                    true
                }
                prepare()
            }
        }
    }.onFailure {
        Log.w(TAG, "Unable to open ambient asset $assetPath: ${it.message}")
    }.getOrNull()

    private fun createFilePlayer(file: File): MediaPlayer? = runCatching {
        FileInputStream(file).use { fis ->
            MediaPlayer().apply {
                setAudioAttributes(audioAttributes)
                setDataSource(fis.fd)
                isLooping = true
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "MediaPlayer error for custom file ${file.name}: what=$what extra=$extra")
                    true
                }
                prepare()
            }
        }
    }.onFailure {
        Log.w(TAG, "Unable to open custom ambient file ${file.name}: ${it.message}")
    }.getOrNull()

    private fun createBrownNoiseTrack(): AudioTrack? = runCatching {
        val sampleRate = 22_050
        val durationSeconds = 4
        val frameCount = sampleRate * durationSeconds
        val pcm = ShortArray(frameCount)
        val rng = Random(42)
        var lastOut = 0.0
        for (i in 0 until frameCount) {
            val white = rng.nextDouble(-1.0, 1.0)
            lastOut = (lastOut + 0.02 * white) / 1.02
            pcm[i] = (lastOut * 3.0 * 0.45 * Short.MAX_VALUE)
                .coerceIn(Short.MIN_VALUE.toDouble(), Short.MAX_VALUE.toDouble())
                .toInt()
                .toShort()
        }
        // Crossfade 200ms tail into start so static loop has no click
        val fadeSamples = (sampleRate * 0.2).toInt()
        for (i in 0 until fadeSamples) {
            val t = i.toFloat() / fadeSamples.toFloat()
            val tailIdx = frameCount - fadeSamples + i
            pcm[i] = (pcm[i] * t + pcm[tailIdx] * (1f - t)).toInt().toShort()
        }

        val byteSize = pcm.size * 2
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        AudioTrack.Builder()
            .setAudioAttributes(audioAttributes)
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(byteSize)
            .build()
            .apply {
                write(pcm, 0, pcm.size)
                setLoopPoints(0, frameCount, -1)
            }
    }.onFailure {
        Log.w(TAG, "Unable to create brown noise AudioTrack: ${it.message}")
    }.getOrNull()

    companion object {
        private const val TAG = "AmbientAudioEngine"
    }
}
