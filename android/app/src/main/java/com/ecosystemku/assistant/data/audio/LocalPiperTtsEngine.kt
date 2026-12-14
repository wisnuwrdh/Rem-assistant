package com.ecosystemku.assistant.data.audio

import android.util.Log
import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

data class LocalPiperAudio(
    val samples: FloatArray,
    val sampleRate: Int,
    val spokenText: String = ""
)

object LocalPiperAudioHelpers {
    private const val SILENCE_AMP_FLOOR = 1e-4f
    private const val MAX_PEAK_CEILING = 0.95f
    private const val MAX_NORMALIZE_GAIN = 1.5f
    const val DEFAULT_SAMPLE_RATE = 22050

    fun normalizeAudio(samples: FloatArray, targetPeak: Float = 0.94f): FloatArray {
        if (samples.isEmpty()) return samples
        var maxAmp = 0f
        for (s in samples) {
            val a = abs(s)
            if (a > maxAmp) maxAmp = a
        }
        if (maxAmp < SILENCE_AMP_FLOOR) return samples
        val safeTarget = targetPeak.coerceIn(0.01f, MAX_PEAK_CEILING)
        val gain = (safeTarget / maxAmp).coerceAtMost(MAX_NORMALIZE_GAIN)
        return FloatArray(samples.size) { i -> samples[i] * gain }
    }

    fun resolveNumThreads(availableProcessors: Int): Int =
        availableProcessors.coerceIn(2, 4)

    private const val SYNTH_TIMEOUT_BASE_MS = 20_000L
    private const val SYNTH_TIMEOUT_PER_CHAR_MS = 150L
    private const val SYNTH_TIMEOUT_MAX_MS = 120_000L

    /** Batas waktu watchdog untuk satu panggilan native `generate()`. */
    fun computeSynthTimeoutMs(textLength: Int): Long =
        (SYNTH_TIMEOUT_BASE_MS + textLength.coerceAtLeast(0) * SYNTH_TIMEOUT_PER_CHAR_MS)
            .coerceIn(SYNTH_TIMEOUT_BASE_MS, SYNTH_TIMEOUT_MAX_MS)

    fun isIdleLongEnough(nowMs: Long, lastUsedMs: Long, minIdleMs: Long): Boolean =
        nowMs - lastUsedMs >= minIdleMs

    // Kode error AudioTrack.write (android.media.AudioTrack.ERROR*), ditulis literal agar
    // helper tetap bisa dites sebagai unit test JVM murni.
    private const val TRACK_ERROR = -1
    private const val TRACK_ERROR_DEAD_OBJECT = -6

    /**
     * `true` bila hasil `AudioTrack.write` negatif karena track mati (mis. rute audio
     * berganti saat headset/Bluetooth dicabut) sehingga layak dibuat ulang dan dicoba lagi.
     */
    fun isRecoverableTrackWriteError(writeResult: Int): Boolean =
        writeResult == TRACK_ERROR_DEAD_OBJECT || writeResult == TRACK_ERROR

    fun computeSliceMouthLevel(
        samples: FloatArray,
        offset: Int,
        count: Int,
        prevSmoothed: Double
    ): Pair<Float, Double> {
        if (samples.isEmpty() || count <= 0 || offset >= samples.size) {
            return 0f to 0.0
        }
        val end = minOf(samples.size, offset + count)
        val actualCount = end - offset
        if (actualCount <= 0) return 0f to 0.0

        var sumSq = 0.0
        for (i in offset until end) {
            val s = samples[i].toDouble().coerceIn(-1.0, 1.0)
            sumSq += s * s
        }
        val rms = sqrt(sumSq / actualCount)
        val db = 20.0 * log10(maxOf(rms, 1e-6))
        val rawLevel = ((db + 40.0) / 26.0).coerceIn(0.0, 1.0)
        val nextSmoothed = if (rawLevel > prevSmoothed) {
            prevSmoothed + (rawLevel - prevSmoothed) * 0.80
        } else {
            prevSmoothed + (rawLevel - prevSmoothed) * 0.35
        }
        val normalized = if (nextSmoothed < 0.03) 0f else nextSmoothed.toFloat()
        return normalized to nextSmoothed
    }
}

class LocalPiperTtsEngine(
    private val onBeforeNativeInit: ((String) -> Unit)? = null,
    private val onNativeInitSuccess: (() -> Unit)? = null,
    private val onNativeInitKotlinFailure: (() -> Unit)? = null
) {
    private val mutex = Mutex()
    private var activeTts: OfflineTts? = null
    private var activeModelDirPath: String? = null

    // Semua panggilan native `generate()` berjalan serial di satu thread khusus supaya bisa
    // diberi watchdog (future.get dengan timeout) dan tidak pernah paralel pada OfflineTts yang sama.
    private var generateExecutor: ExecutorService = newGenerateExecutor()
    private var inFlightGenerate: Future<*>? = null

    @Volatile
    private var lastUsedAtMs: Long = nowMs()

    suspend fun ensureInitialized(modelDir: File): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                ensureInitializedLocked(modelDir)
                touch()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }

    suspend fun synthesize(
        cleanText: String,
        modelDir: File,
        speed: Float = 1.0f
    ): Result<LocalPiperAudio> =
        withContext(Dispatchers.IO) {
            if (cleanText.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Teks TTS kosong."))
            }
            val safeSpeed = speed.coerceIn(0.5f, 2.0f)
            mutex.withLock {
                try {
                    val tts = ensureInitializedLocked(modelDir)
                    val generated = generateWithWatchdog(tts, cleanText, safeSpeed)
                    if (generated.samples.isEmpty()) {
                        throw IllegalStateException("Piper TTS menghasilkan audio kosong.")
                    }
                    val normalized = LocalPiperAudioHelpers.normalizeAudio(
                        samples = generated.samples,
                        targetPeak = 0.94f
                    )
                    val rate = generated.sampleRate.takeIf { it > 0 }
                        ?: LocalPiperAudioHelpers.DEFAULT_SAMPLE_RATE
                    Result.success(
                        LocalPiperAudio(
                            samples = normalized,
                            sampleRate = rate,
                            spokenText = cleanText
                        )
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Result.failure(t)
                } finally {
                    touch()
                }
            }
        }

    suspend fun unload() {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                releaseLocked()
            }
        }
    }

    /**
     * Melepas model dari memori bila tidak dipakai minimal [minIdleMs]. Mengembalikan `true`
     * bila model sudah tidak termuat (baru dilepas atau memang belum termuat).
     */
    suspend fun unloadIfIdle(minIdleMs: Long): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (activeTts == null) return@withLock true
            if (!LocalPiperAudioHelpers.isIdleLongEnough(nowMs(), lastUsedAtMs, minIdleMs)) {
                return@withLock false
            }
            releaseLocked()
            true
        }
    }

    /** Melepas model dan menghentikan thread native. Engine tidak boleh dipakai lagi. */
    suspend fun close() {
        unload()
        withContext(Dispatchers.IO) {
            mutex.withLock { generateExecutor.shutdown() }
        }
    }

    private fun touch() {
        lastUsedAtMs = nowMs()
    }

    private suspend fun generateWithWatchdog(
        tts: OfflineTts,
        text: String,
        speed: Float = 1.0f
    ): GeneratedAudio {
        val timeoutMs = LocalPiperAudioHelpers.computeSynthTimeoutMs(text.length)
        val future = generateExecutor.submit(Callable { tts.generate(text = text, sid = 0, speed = speed) })
        inFlightGenerate = future
        try {
            val result = runInterruptible { future.get(timeoutMs, TimeUnit.MILLISECONDS) }
            inFlightGenerate = null
            return result
        } catch (e: TimeoutException) {
            Log.e(TAG, "Piper generate() macet lebih dari ${timeoutMs}ms; instance ditinggalkan dan dibuat ulang.")
            abandonActiveLocked()
            throw IllegalStateException(
                "Sintesis Piper lokal macet (> ${timeoutMs / 1000} detik) dan dihentikan. Coba lagi."
            )
        } catch (e: ExecutionException) {
            inFlightGenerate = null
            throw e.cause ?: e
        }
        // CancellationException (coroutine dibatalkan) sengaja dibiarkan lewat: native generate
        // tidak bisa diinterupsi, dan inFlightGenerate tetap tercatat agar release menunggunya.
    }

    private fun ensureInitializedLocked(modelDir: File): OfflineTts {
        val canonicalPath = modelDir.absolutePath
        val existing = activeTts
        if (existing != null && activeModelDirPath == canonicalPath) {
            return existing
        }

        releaseLocked()

        val inference = LocalPiperOnnxMetadataHelper.prepareAndValidateForSherpa(modelDir)
        val numThreads = LocalPiperAudioHelpers.resolveNumThreads(
            Runtime.getRuntime().availableProcessors()
        )
        val vitsConfig = OfflineTtsVitsModelConfig(
            model = File(modelDir, LocalPiperZipExtractor.MODEL_FILENAME).absolutePath,
            tokens = File(modelDir, LocalPiperZipExtractor.TOKENS_FILENAME).absolutePath,
            dataDir = File(modelDir, LocalPiperZipExtractor.ESPEAK_DIRNAME).absolutePath,
            noiseScale = inference.noiseScale,
            noiseScaleW = inference.noiseScaleW,
            lengthScale = inference.lengthScale
        )
        val modelConfig = OfflineTtsModelConfig(
            vits = vitsConfig,
            numThreads = numThreads,
            debug = false,
            provider = "cpu"
        )
        val ttsConfig = OfflineTtsConfig(model = modelConfig)
        onBeforeNativeInit?.invoke(canonicalPath)
        val created = try {
            OfflineTts(assetManager = null, config = ttsConfig)
        } catch (t: Throwable) {
            onNativeInitKotlinFailure?.invoke()
            throw t
        }
        onNativeInitSuccess?.invoke()
        activeTts = created
        activeModelDirPath = canonicalPath
        return created
    }

    private fun releaseLocked() {
        val tts = activeTts ?: return
        activeTts = null
        activeModelDirPath = null
        val pending = inFlightGenerate
        if (pending != null && !pending.isDone) {
            deferFreeLocked(tts)
        } else {
            inFlightGenerate = null
            runCatching { tts.free() }
        }
    }

    /** Dipakai saat generate() macet: instance dibuang tanpa free() sekarang (bisa crash native). */
    private fun abandonActiveLocked() {
        val tts = activeTts
        activeTts = null
        activeModelDirPath = null
        if (tts != null) {
            deferFreeLocked(tts)
        } else {
            replaceExecutorLocked()
        }
    }

    /**
     * free() baru dijalankan setelah generate() yang sedang berjalan selesai (antre di executor
     * lama), sementara panggilan berikutnya memakai executor baru.
     */
    private fun deferFreeLocked(tts: OfflineTts) {
        val old = generateExecutor
        replaceExecutorLocked()
        old.execute { runCatching { tts.free() } }
        old.shutdown()
    }

    private fun replaceExecutorLocked() {
        inFlightGenerate = null
        generateExecutor = newGenerateExecutor()
    }

    private companion object {
        const val TAG = "LocalPiperTtsEngine"

        fun nowMs(): Long = System.nanoTime() / 1_000_000L

        fun newGenerateExecutor(): ExecutorService =
            Executors.newSingleThreadExecutor { r ->
                Thread(r, "piper-generate").apply { isDaemon = true }
            }
    }
}

/**
 * Satu engine Piper bersama untuk seluruh proses. Sebelumnya `AsistenViewModel` dan
 * `AssistOverlayViewModel` masing-masing memuat salinan model sendiri (memori dobel dan
 * flag init-pending berbenturan). Engine dilepas penuh saat pemakai terakhir selesai.
 */
object LocalPiperEngineHolder {
    private var engine: LocalPiperTtsEngine? = null
    private var refCount = 0

    @Synchronized
    fun acquire(factory: () -> LocalPiperTtsEngine): LocalPiperTtsEngine {
        val current = engine ?: factory().also { engine = it }
        refCount++
        return current
    }

    /** Mengembalikan engine yang harus di-`close()` bila ini pemakai terakhir, selain itu `null`. */
    @Synchronized
    fun release(): LocalPiperTtsEngine? {
        if (refCount <= 0) return null
        refCount--
        if (refCount > 0) return null
        val last = engine
        engine = null
        return last
    }
}
