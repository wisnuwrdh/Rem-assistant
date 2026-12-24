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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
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
    private val proceduralTracks = mutableMapOf<String, AudioTrack>()
    private val failedProcedural = mutableSetOf<String>()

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

        val procToRemove = proceduralTracks.keys.filter { id ->
            (cleanVolumes[id] ?: 0f) <= 0.005f
        }
        procToRemove.forEach { id ->
            releaseProceduralTrackOnWorker(id)
            failedProcedural.remove(id)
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

                AmbientChannelKind.PROCEDURAL_BROWN_NOISE,
                AmbientChannelKind.PROCEDURAL_PINK_NOISE,
                AmbientChannelKind.PROCEDURAL_WHITE_NOISE,
                AmbientChannelKind.PROCEDURAL_SOFT_FAN,
                AmbientChannelKind.PROCEDURAL_CLOCK_TICK -> {
                    if (channel.id in failedProcedural) return@forEach
                    val track = proceduralTracks[channel.id] ?: createProceduralTrack(channel.kind)?.also {
                        proceduralTracks[channel.id] = it
                    }
                    if (track == null) {
                        failedProcedural.add(channel.id)
                        return@forEach
                    }
                    runCatching {
                        track.setVolume(finalVol)
                        if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                            track.play()
                        }
                    }.onFailure {
                        Log.w(TAG, "Failed playing procedural track ${channel.id}: ${it.message}")
                        releaseProceduralTrackOnWorker(channel.id)
                        failedProcedural.add(channel.id)
                    }
                }
            }
        }
    }

    private fun releaseAllOnWorker() {
        val keys = mediaPlayers.keys.toList()
        keys.forEach { releaseMediaPlayerOnWorker(it) }
        loadedCustomPath = null
        val procKeys = proceduralTracks.keys.toList()
        procKeys.forEach { releaseProceduralTrackOnWorker(it) }
    }

    private fun releaseMediaPlayerOnWorker(id: String) {
        val mp = mediaPlayers.remove(id) ?: return
        runCatching {
            if (mp.isPlaying) mp.stop()
        }
        runCatching { mp.release() }
    }

    private fun releaseProceduralTrackOnWorker(id: String) {
        val track = proceduralTracks.remove(id) ?: return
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

    private fun createProceduralTrack(kind: AmbientChannelKind): AudioTrack? {
        var track: AudioTrack? = null
        return try {
            val sampleRate = 22_050
            val (pcm, loopEnd) = when (kind) {
                AmbientChannelKind.PROCEDURAL_BROWN_NOISE -> synthesizeBrownNoise(sampleRate)
                AmbientChannelKind.PROCEDURAL_PINK_NOISE -> synthesizePinkNoise(sampleRate)
                AmbientChannelKind.PROCEDURAL_WHITE_NOISE -> synthesizeWhiteNoise(sampleRate)
                AmbientChannelKind.PROCEDURAL_SOFT_FAN -> synthesizeSoftFan(sampleRate)
                AmbientChannelKind.PROCEDURAL_CLOCK_TICK -> synthesizeClockTick(sampleRate)
                else -> return null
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
                Log.w(TAG, "Procedural track ($kind) short write: $written/${pcm.size}")
                runCatching { built.release() }
                return null
            }
            val loopStatus = built.setLoopPoints(0, loopEnd, -1)
            if (loopStatus != AudioTrack.SUCCESS) {
                Log.w(TAG, "Procedural track ($kind) setLoopPoints failed: $loopStatus")
                runCatching { built.release() }
                return null
            }
            built
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to create procedural AudioTrack ($kind): ${t.message}")
            runCatching { track?.release() }
            null
        }
    }

    private fun synthesizeBrownNoise(sampleRate: Int): Pair<ShortArray, Int> {
        val frameCount = sampleRate * 4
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
        return crossfadeSeamless(pcm, (sampleRate * 0.2).toInt())
    }

    private fun synthesizePinkNoise(sampleRate: Int): Pair<ShortArray, Int> {
        val frameCount = sampleRate * 4
        val raw = DoubleArray(frameCount)
        val rng = Random(101)
        var b0 = 0.0; var b1 = 0.0; var b2 = 0.0
        var b3 = 0.0; var b4 = 0.0; var b5 = 0.0; var b6 = 0.0
        var peak = 1e-6
        for (i in 0 until frameCount) {
            val white = rng.nextDouble(-1.0, 1.0)
            b0 = 0.99886 * b0 + white * 0.0555179
            b1 = 0.99332 * b1 + white * 0.0750759
            b2 = 0.96900 * b2 + white * 0.1538520
            b3 = 0.86650 * b3 + white * 0.3104856
            b4 = 0.55000 * b4 + white * 0.5329522
            b5 = -0.7616 * b5 - white * 0.0168980
            val sample = b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362
            b6 = white * 0.115926
            raw[i] = sample
            val mag = abs(sample)
            if (mag > peak) peak = mag
        }
        val gain = (0.42 * Short.MAX_VALUE) / peak
        val pcm = ShortArray(frameCount) { i ->
            (raw[i] * gain).coerceIn(Short.MIN_VALUE.toDouble(), Short.MAX_VALUE.toDouble()).toInt().toShort()
        }
        return crossfadeSeamless(pcm, (sampleRate * 0.2).toInt())
    }

    private fun synthesizeWhiteNoise(sampleRate: Int): Pair<ShortArray, Int> {
        val frameCount = sampleRate * 4
        val pcm = ShortArray(frameCount)
        val rng = Random(202)
        // Low-pass ringan agar white noise tetap lembut dan tidak menusuk telinga.
        var lp = 0.0
        val scale = 0.28 * Short.MAX_VALUE
        for (i in 0 until frameCount) {
            val white = rng.nextDouble(-1.0, 1.0)
            lp += 0.55 * (white - lp)
            pcm[i] = (lp * scale)
                .coerceIn(Short.MIN_VALUE.toDouble(), Short.MAX_VALUE.toDouble())
                .toInt()
                .toShort()
        }
        return crossfadeSeamless(pcm, (sampleRate * 0.2).toInt())
    }

    private fun synthesizeSoftFan(sampleRate: Int): Pair<ShortArray, Int> {
        val durationSeconds = 4
        val frameCount = sampleRate * durationSeconds
        val raw = DoubleArray(frameCount)
        val rng = Random(303)
        var brown = 0.0
        var lp1 = 0.0
        var lp2 = 0.0
        var peak = 1e-6
        val twoPiOverLen = (2.0 * PI) / frameCount.toDouble()
        for (i in 0 until frameCount) {
            val white = rng.nextDouble(-1.0, 1.0)
            brown = (brown + 0.03 * white) / 1.03
            lp1 += 0.14 * (white - lp1)
            lp2 += 0.14 * (lp1 - lp2)
            // Siklus integer (16 & 1 siklus/4 detik) agar sambungan loop halus.
            val bladeMod = 0.88 + 0.12 * sin(twoPiOverLen * 16.0 * i)
            val airSwell = 0.94 + 0.06 * sin(twoPiOverLen * 1.0 * i)
            val hum = 0.08 * sin(twoPiOverLen * 240.0 * i)
            val sample = (brown * 2.1 + lp2 * 1.4 + hum) * bladeMod * airSwell
            raw[i] = sample
            val mag = abs(sample)
            if (mag > peak) peak = mag
        }
        val gain = (0.48 * Short.MAX_VALUE) / peak
        val pcm = ShortArray(frameCount) { i ->
            (raw[i] * gain).coerceIn(Short.MIN_VALUE.toDouble(), Short.MAX_VALUE.toDouble()).toInt().toShort()
        }
        return crossfadeSeamless(pcm, (sampleRate * 0.2).toInt())
    }

    private fun synthesizeClockTick(sampleRate: Int): Pair<ShortArray, Int> {
        val frameCount = sampleRate * 2
        val pcm = ShortArray(frameCount)
        val rng = Random(404)
        val pulseLen = (sampleRate * 0.06).toInt()

        fun writePulse(startIdx: Int, bodyHz: Double, overtoneHz: Double, amp: Double, decaySec: Double) {
            for (k in 0 until pulseLen) {
                val idx = startIdx + k
                if (idx >= frameCount) break
                val t = k.toDouble() / sampleRate.toDouble()
                val env = exp(-t / decaySec)
                val body = sin(2.0 * PI * bodyHz * t)
                val overtone = 0.35 * sin(2.0 * PI * overtoneHz * t) * exp(-t / (decaySec * 0.5))
                val woodClick = 0.25 * rng.nextDouble(-1.0, 1.0) * exp(-t / 0.0025)
                val sample = (body + overtone + woodClick) * env * amp * Short.MAX_VALUE
                pcm[idx] = (pcm[idx] + sample.toInt())
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
        }

        // Tick di detik 0.0 dan tock sedikit lebih rendah di detik 1.0.
        writePulse(0, bodyHz = 1120.0, overtoneHz = 2380.0, amp = 0.38, decaySec = 0.011)
        writePulse(sampleRate, bodyHz = 880.0, overtoneHz = 1860.0, amp = 0.31, decaySec = 0.013)
        return pcm to frameCount
    }

    private fun crossfadeSeamless(pcm: ShortArray, fadeSamples: Int): Pair<ShortArray, Int> {
        val loopEnd = pcm.size - fadeSamples
        for (i in 0 until fadeSamples) {
            val t = i.toFloat() / fadeSamples.toFloat()
            val tailIdx = loopEnd + i
            pcm[i] = (pcm[i] * t + pcm[tailIdx] * (1f - t)).toInt().toShort()
        }
        return pcm to loopEnd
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
