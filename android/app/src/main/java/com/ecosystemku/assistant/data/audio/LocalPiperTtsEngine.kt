package com.ecosystemku.assistant.data.audio

import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

data class LocalPiperAudio(
    val samples: FloatArray,
    val sampleRate: Int
)

object LocalPiperAudioHelpers {
    private const val SILENCE_AMP_FLOOR = 1e-4f
    private const val MAX_PEAK_CEILING = 0.95f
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
        val gain = safeTarget / maxAmp
        return FloatArray(samples.size) { i -> samples[i] * gain }
    }

    fun resolveNumThreads(availableProcessors: Int): Int =
        availableProcessors.coerceIn(2, 4)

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

    suspend fun ensureInitialized(modelDir: File): Result<Unit> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                ensureInitializedLocked(modelDir)
                Unit
            }
        }
    }

    suspend fun synthesize(cleanText: String, modelDir: File): Result<LocalPiperAudio> =
        withContext(Dispatchers.IO) {
            if (cleanText.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Teks TTS kosong."))
            }
            mutex.withLock {
                runCatching {
                    val tts = ensureInitializedLocked(modelDir)
                    val generated = tts.generate(text = cleanText, sid = 0, speed = 1.0f)
                    if (generated.samples.isEmpty()) {
                        throw IllegalStateException("Piper TTS menghasilkan audio kosong.")
                    }
                    val normalized = LocalPiperAudioHelpers.normalizeAudio(
                        samples = generated.samples,
                        targetPeak = 0.94f
                    )
                    val rate = generated.sampleRate.takeIf { it > 0 }
                        ?: LocalPiperAudioHelpers.DEFAULT_SAMPLE_RATE
                    LocalPiperAudio(samples = normalized, sampleRate = rate)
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
        runCatching { activeTts?.free() }
        activeTts = null
        activeModelDirPath = null
    }
}
