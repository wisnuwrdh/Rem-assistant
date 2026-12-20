package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * Mesin pemutar ambient multi-layer khusus foreground.
 * - Seluruh `MediaPlayer.prepare()` dan sintesis PCM `brown_noise` dijalankan di executor
 *   background tunggal agar Main thread bebas jank/ANR.
 * - Hanya membuat player untuk kanal dengan volume > 0f dan langsung melepasnya saat 0/pause/stop.
 * - Tidak meminta audio focus eksklusif agar tidak mematikan TTS Rem atau musik lokal.
 */
class AmbientAudioEngine(
    private val context: Context
) {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "AmbientAudioEngine").apply { isDaemon = true }
    }
    private val stateGen = AtomicLong(0L)

    // Hanya diakses dari thread executor
    private val mediaPlayers = mutableMapOf<String, MediaPlayer>()
    private val failedChannels = mutableSetOf<String>()
    private var loadedCustomPath: String? = null
    private var failedCustomPath: String? = null
    private var brownNoiseTrack: AudioTrack? = null
    private var brownNoiseFailed = false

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
        val gen = stateGen.incrementAndGet()
        val snapshotVolumes = AmbientStateCodec.sanitizeVolumes(volumes)
        val safeGain = gainMultiplier.coerceIn(0f, 1f)
        val customPath = customMusicFile?.absolutePath
        if (executor.isShutdown) return
        executor.execute {
            if (gen != stateGen.get()) return@execute
            applyStateOnWorker(active, snapshotVolumes, customPath, safeGain)
        }
    }

    fun releaseAll() {
        val gen = stateGen.incrementAndGet()
        if (executor.isShutdown) return
        executor.execute {
            if (gen != stateGen.get()) return@execute
            releaseAllOnWorker()
        }
    }

    fun shutdown() {
        stateGen.incrementAndGet()
        if (executor.isShutdown) return
        executor.execute {
            releaseAllOnWorker()
        }
        executor.shutdown()
    }

    private fun applyStateOnWorker(
        active: Boolean,
        cleanVolumes: Map<String, Float>,
        customPath: String?,
        safeGain: Float
    ) {
        if (!active) {
            releaseAllOnWorker()
            return
        }

        // Release players for channels whose volume dropped to 0
        val toRemove = mediaPlayers.keys.filter { id ->
            (cleanVolumes[id] ?: 0f) <= 0.005f
        }
        toRemove.forEach { id ->
            releaseMediaPlayerOnWorker(id)
            failedChannels.remove(id)
        }

        val customFile = customPath?.let { File(it) }
        val customVol = cleanVolumes[AmbientChannel.CUSTOM_MUSIC.id] ?: 0f
        if (customVol <= 0.005f || customFile == null || !customFile.exists()) {
            releaseMediaPlayerOnWorker(AmbientChannel.CUSTOM_MUSIC.id)
            loadedCustomPath = null
            if (customPath != failedCustomPath) {
                failedCustomPath = null
            }
        } else {
            if (loadedCustomPath != customPath) {
                releaseMediaPlayerOnWorker(AmbientChannel.CUSTOM_MUSIC.id)
                loadedCustomPath = null
            }
            if (customPath != failedCustomPath) {
                failedCustomPath = null
            }
        }

        AmbientChannel.entries.forEach { channel ->
            val rawVol = cleanVolumes[channel.id] ?: 0f
            if (rawVol <= 0.005f) return@forEach
            val finalVol = (rawVol * safeGain).coerceIn(0f, 1f)

            when (channel.kind) {
                AmbientChannelKind.BUNDLED_ASSET -> {
                    if (channel.id in failedChannels) return@forEach
                    val assetPath = channel.assetPath ?: return@forEach
                    val mp = mediaPlayers[channel.id] ?: createAssetPlayer(channel.id, assetPath)?.also {
                        mediaPlayers[channel.id] = it
                    }
                    if (mp == null) {
                        failedChannels.add(channel.id)
                        return@forEach
                    }
                    runCatching {
                        mp.setVolume(finalVol, finalVol)
                        if (!mp.isPlaying) mp.start()
                    }.onFailure {
                        Log.w(TAG, "Failed playing ambient asset ${channel.id}: ${it.message}")
                        releaseMediaPlayerOnWorker(channel.id)
                        failedChannels.add(channel.id)
                    }
                }

                AmbientChannelKind.CUSTOM_FILE -> {
                    val file = customFile ?: return@forEach
                    if (!file.exists()) return@forEach
                    val path = file.absolutePath
                    if (path == failedCustomPath) return@forEach
                    val mp = mediaPlayers[channel.id] ?: createFilePlayer(channel.id, file)?.also {
                        mediaPlayers[channel.id] = it
                        loadedCustomPath = path
                    }
                    if (mp == null) {
                        failedCustomPath = path
                        return@forEach
                    }
                    runCatching {
                        mp.setVolume(finalVol, finalVol)
                        if (!mp.isPlaying) mp.start()
                    }.onFailure {
                        Log.w(TAG, "Failed playing custom ambient music: ${it.message}")
                        releaseMediaPlayerOnWorker(channel.id)
                        loadedCustomPath = null
                        failedCustomPath = path
                    }
                }

                AmbientChannelKind.PROCEDURAL_BROWN_NOISE -> {
                    if (brownNoiseFailed) return@forEach
                    val track = brownNoiseTrack ?: createBrownNoiseTrack()?.also {
                        brownNoiseTrack = it
                    }
                    if (track == null) {
                        brownNoiseFailed = true
                        return@forEach
                    }
                    runCatching {
                        track.setVolume(finalVol)
                        if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                            track.play()
                        }
                    }.onFailure {
                        Log.w(TAG, "Failed playing brown noise: ${it.message}")
                        releaseBrownNoiseOnWorker()
                        brownNoiseFailed = true
                    }
                }
            }
        }

        if ((cleanVolumes[AmbientChannel.BROWN_NOISE.id] ?: 0f) <= 0.005f) {
            releaseBrownNoiseOnWorker()
            brownNoiseFailed = false
        }
    }

    private fun releaseAllOnWorker() {
        val keys = mediaPlayers.keys.toList()
        keys.forEach { releaseMediaPlayerOnWorker(it) }
        loadedCustomPath = null
        releaseBrownNoiseOnWorker()
    }

    private fun releaseMediaPlayerOnWorker(id: String) {
        val mp = mediaPlayers.remove(id) ?: return
        runCatching {
            if (mp.isPlaying) mp.stop()
        }
        runCatching { mp.release() }
    }

    private fun releaseBrownNoiseOnWorker() {
        val track = brownNoiseTrack ?: return
        brownNoiseTrack = null
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
        }
        runCatching { track.release() }
    }

    private fun handleAsyncPlayerError(channelId: String, player: MediaPlayer, what: Int, extra: Int) {
        Log.w(TAG, "MediaPlayer async error for $channelId: what=$what extra=$extra")
        if (executor.isShutdown) return
        executor.execute {
            if (mediaPlayers[channelId] === player) {
                releaseMediaPlayerOnWorker(channelId)
                if (channelId == AmbientChannel.CUSTOM_MUSIC.id) {
                    failedCustomPath = loadedCustomPath
                    loadedCustomPath = null
                } else {
                    failedChannels.add(channelId)
                }
            } else {
                runCatching { player.release() }
            }
        }
    }

    private fun createAssetPlayer(channelId: String, assetPath: String): MediaPlayer? {
        var player: MediaPlayer? = null
        return try {
            context.assets.openFd(assetPath).use { afd ->
                val mp = MediaPlayer()
                player = mp
                mp.setAudioAttributes(audioAttributes)
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                mp.isLooping = true
                mp.setOnErrorListener { failed, what, extra ->
                    handleAsyncPlayerError(channelId, failed, what, extra)
                    true
                }
                mp.prepare()
                mp
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to open ambient asset $assetPath: ${t.message}")
            runCatching { player?.release() }
            null
        }
    }

    private fun createFilePlayer(channelId: String, file: File): MediaPlayer? {
        var player: MediaPlayer? = null
        return try {
            FileInputStream(file).use { fis ->
                val mp = MediaPlayer()
                player = mp
                mp.setAudioAttributes(audioAttributes)
                mp.setDataSource(fis.fd)
                mp.isLooping = true
                mp.setOnErrorListener { failed, what, extra ->
                    handleAsyncPlayerError(channelId, failed, what, extra)
                    true
                }
                mp.prepare()
                mp
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to open custom ambient file ${file.name}: ${t.message}")
            runCatching { player?.release() }
            null
        }
    }

    private fun createBrownNoiseTrack(): AudioTrack? {
        var track: AudioTrack? = null
        return try {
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
            // Crossfade 200ms tail ke awal lalu loop hanya sampai (frameCount - fadeSamples)
            // agar sambungan seamless tanpa lompatan 200ms.
            val fadeSamples = (sampleRate * 0.2).toInt()
            val loopEnd = frameCount - fadeSamples
            for (i in 0 until fadeSamples) {
                val t = i.toFloat() / fadeSamples.toFloat()
                val tailIdx = loopEnd + i
                pcm[i] = (pcm[i] * t + pcm[tailIdx] * (1f - t)).toInt().toShort()
            }

            val byteSize = pcm.size * 2
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            val built = AudioTrack.Builder()
                .setAudioAttributes(audioAttributes)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(byteSize)
                .build()
            track = built
            val written = built.write(pcm, 0, pcm.size)
            if (written != pcm.size) {
                Log.w(TAG, "Brown noise short write: $written/${pcm.size}")
                runCatching { built.release() }
                return null
            }
            val loopStatus = built.setLoopPoints(0, loopEnd, -1)
            if (loopStatus != AudioTrack.SUCCESS) {
                Log.w(TAG, "Brown noise setLoopPoints failed: $loopStatus")
                runCatching { built.release() }
                return null
            }
            built
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to create brown noise AudioTrack: ${t.message}")
            runCatching { track?.release() }
            null
        }
    }

    companion object {
        private const val TAG = "AmbientAudioEngine"

        fun probeDecodableAudioFile(file: File): Boolean {
            if (!file.exists() || file.length() <= 0L) return false
            var mp: MediaPlayer? = null
            return try {
                FileInputStream(file).use { fis ->
                    val probe = MediaPlayer()
                    mp = probe
                    probe.setDataSource(fis.fd)
                    probe.prepare()
                }
                true
            } catch (_: Throwable) {
                false
            } finally {
                runCatching { mp?.release() }
            }
        }
    }
}
