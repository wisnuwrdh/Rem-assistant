package com.ecosystemku.assistant.data.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.text.Normalizer
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.isFinite
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class SupertonicTtsEngine(
    private val modelManager: SupertonicModelManager
) {
    private data class SupertonicConfig(
        val sampleRate: Int,
        val baseChunkSize: Int,
        val chunkCompressFactor: Int,
        val latentDim: Int
    )

    private class LoadedStyle(
        val styleKey: String,
        val ttlTensor: OnnxTensor,
        val dpTensor: OnnxTensor
    ) {
        fun close() {
            runCatching { ttlTensor.close() }
            runCatching { dpTensor.close() }
        }
    }

    private class LoadedRuntime(
        val env: OrtEnvironment,
        val config: SupertonicConfig,
        val indexer: LongArray,
        val dpSession: OrtSession,
        val textEncSession: OrtSession,
        val vectorEstSession: OrtSession,
        val vocoderSession: OrtSession,
        var style: LoadedStyle? = null
    ) {
        fun close() {
            style?.close()
            style = null
            runCatching { dpSession.close() }
            runCatching { textEncSession.close() }
            runCatching { vectorEstSession.close() }
            runCatching { vocoderSession.close() }
        }
    }

    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val idleScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var idleUnloadJob: Job? = null
    private var runtime: LoadedRuntime? = null
    @Volatile
    private var keepWarm: Boolean = false

    fun isModelAvailable(): Boolean = modelManager.getStatus().isInstalled

    fun isLoaded(): Boolean = runtime != null

    fun setKeepWarm(warm: Boolean) {
        keepWarm = warm
        if (warm) {
            idleUnloadJob?.cancel()
            idleUnloadJob = null
        } else {
            scheduleUnloadAsync()
        }
    }

    suspend fun prewarm(
        voiceName: String = modelManager.getSelectedVoice(),
        blendVoice: String? = modelManager.getTuning().blendVoice,
        blendRatio: Float = modelManager.getTuning().blendRatio
    ): Boolean = withContext(Dispatchers.Default) {
        if (!isModelAvailable()) return@withContext false
        mutex.withLock {
            idleUnloadJob?.cancel()
            idleUnloadJob = null
            runCatching { ensureLoadedLocked(voiceName, blendVoice, blendRatio) }
                .onFailure { err -> Log.e(TAG, "Failed to prewarm Supertonic ONNX", err) }
                .isSuccess
        }
    }

    suspend fun synthesizeChunkToWavFile(
        text: String,
        outFile: File,
        voiceName: String = modelManager.getSelectedVoice(),
        lang: String = "id",
        totalSteps: Int = DEFAULT_STEPS,
        speed: Float = DEFAULT_SPEED,
        blendVoice: String? = null,
        blendRatio: Float = 0f
    ): Boolean = withContext(Dispatchers.Default) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return@withContext false

        mutex.withLock {
            idleUnloadJob?.cancel()
            val rt = runCatching {
                ensureLoadedLocked(voiceName, blendVoice, blendRatio)
            }.getOrElse { err ->
                Log.e(TAG, "Failed to load Supertonic ONNX runtime", err)
                return@withLock false
            }
            val style = rt.style ?: return@withLock false

            val ok = runCatching {
                val safeLang = if (lang in AVAILABLE_LANGS) lang else "na"
                val textIds = encodeTextToIds(cleanText, safeLang, rt.indexer)
                if (textIds.isEmpty()) return@runCatching false

                val wavSamples = runInferenceLocked(
                    rt = rt,
                    style = style,
                    textIds = textIds,
                    totalSteps = totalSteps.coerceIn(SupertonicTuningConfig.MIN_STEPS, SupertonicTuningConfig.MAX_STEPS),
                    speed = speed.coerceIn(0.6f, 1.6f)
                ) ?: return@runCatching false

                writeWav16BitMono(outFile, wavSamples, rt.config.sampleRate)
                true
            }.getOrElse { err ->
                Log.e(TAG, "Supertonic ONNX inference error", err)
                false
            }

            scheduleIdleUnloadLocked()
            ok
        }
    }

    fun scheduleUnloadAsync() {
        idleScope.launch {
            unload()
        }
    }

    suspend fun unload() {
        mutex.withLock {
            idleUnloadJob?.cancel()
            idleUnloadJob = null
            runtime?.close()
            runtime = null
        }
    }

    private fun scheduleIdleUnloadLocked() {
        idleUnloadJob?.cancel()
        if (keepWarm) {
            idleUnloadJob = null
            return
        }
        idleUnloadJob = idleScope.launch {
            delay(IDLE_UNLOAD_DELAY_MS)
            if (!keepWarm) {
                unload()
            }
        }
    }

    private fun ensureLoadedLocked(
        voiceName: String,
        blendVoice: String?,
        blendRatio: Float
    ): LoadedRuntime {
        val targetKey = styleCacheKey(voiceName, blendVoice, blendRatio)
        val existing = runtime
        if (existing != null) {
            if (existing.style?.styleKey != targetKey) {
                existing.style?.close()
                existing.style = loadStyleLocked(existing.env, voiceName, blendVoice, blendRatio)
            }
            return existing
        }

        val root = modelManager.modelRootDir
        val config = loadConfig(File(root, "tts.json"))
        val indexer = loadIndexer(File(root, "unicode_indexer.json"))
        val env = OrtEnvironment.getEnvironment()
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(INTRA_OP_THREADS)
            setInterOpNumThreads(1)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }

        val dpSession = env.createSession(File(root, "duration_predictor.onnx").absolutePath, opts)
        val textEncSession = env.createSession(File(root, "text_encoder.onnx").absolutePath, opts)
        val vectorEstSession = env.createSession(File(root, "vector_estimator.onnx").absolutePath, opts)
        val vocoderSession = env.createSession(File(root, "vocoder.onnx").absolutePath, opts)
        runCatching { opts.close() }

        val rt = LoadedRuntime(
            env = env,
            config = config,
            indexer = indexer,
            dpSession = dpSession,
            textEncSession = textEncSession,
            vectorEstSession = vectorEstSession,
            vocoderSession = vocoderSession
        )
        rt.style = loadStyleLocked(env, voiceName, blendVoice, blendRatio)
        runtime = rt
        return rt
    }

    private fun loadConfig(file: File): SupertonicConfig {
        val root = json.parseToJsonElement(file.readText()).jsonObject
        val ae = root["ae"]!!.jsonObject
        val ttl = root["ttl"]!!.jsonObject
        return SupertonicConfig(
            sampleRate = ae["sample_rate"]!!.jsonPrimitive.int,
            baseChunkSize = ae["base_chunk_size"]!!.jsonPrimitive.int,
            chunkCompressFactor = ttl["chunk_compress_factor"]!!.jsonPrimitive.int,
            latentDim = ttl["latent_dim"]!!.jsonPrimitive.int
        )
    }

    private fun loadIndexer(file: File): LongArray {
        val arr = json.parseToJsonElement(file.readText()).jsonArray
        return LongArray(arr.size) { idx -> arr[idx].jsonPrimitive.long }
    }

    private data class ParsedStyleData(
        val resolvedName: String,
        val ttlDims: LongArray,
        val ttlFlat: FloatArray,
        val dpDims: LongArray,
        val dpFlat: FloatArray
    )

    private fun parseStyleFile(styleFile: File): ParsedStyleData {
        val root = json.parseToJsonElement(styleFile.readText()).jsonObject
        val ttlObj = root["style_ttl"]!!.jsonObject
        val ttlDims = ttlObj["dims"]!!.jsonArray.map { it.jsonPrimitive.long }.toLongArray()
        val ttlFlat = flattenFloat3D(ttlObj["data"]!!.jsonArray)

        val dpObj = root["style_dp"]!!.jsonObject
        val dpDims = dpObj["dims"]!!.jsonArray.map { it.jsonPrimitive.long }.toLongArray()
        val dpFlat = flattenFloat3D(dpObj["data"]!!.jsonArray)
        return ParsedStyleData(
            resolvedName = styleFile.name.removeSuffix(".json"),
            ttlDims = ttlDims,
            ttlFlat = ttlFlat,
            dpDims = dpDims,
            dpFlat = dpFlat
        )
    }

    private fun loadStyleLocked(
        env: OrtEnvironment,
        voiceName: String,
        blendVoice: String?,
        blendRatio: Float
    ): LoadedStyle {
        val primaryFile = modelManager.resolveVoiceStyleFile(voiceName)
            ?: throw IllegalStateException("File voice_style tidak ditemukan")
        val primary = parseStyleFile(primaryFile)

        val cleanBlend = blendVoice?.trim()?.takeIf { it.isNotEmpty() && !it.equals(primary.resolvedName, ignoreCase = true) }
        val ratio = blendRatio.coerceIn(0f, SupertonicTuningConfig.MAX_BLEND_RATIO)
        var finalTtl = primary.ttlFlat
        var finalDp = primary.dpFlat

        if (cleanBlend != null && ratio > 0.01f) {
            val secFile = modelManager.resolveVoiceStyleFile(cleanBlend)
            if (secFile != null) {
                runCatching { parseStyleFile(secFile) }.getOrNull()?.let { sec ->
                    if (sec.ttlDims.contentEquals(primary.ttlDims) && sec.dpDims.contentEquals(primary.dpDims)) {
                        val rowDim = primary.ttlDims.lastOrNull()?.toInt() ?: 0
                        finalTtl = blendStyleTensors(primary.ttlFlat, sec.ttlFlat, ratio, rowDim = rowDim)
                        finalDp = blendStyleTensors(primary.dpFlat, sec.dpFlat, ratio, rowDim = 0)
                    }
                }
            }
        }

        val ttlTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(finalTtl), primary.ttlDims)
        val dpTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(finalDp), primary.dpDims)
        return LoadedStyle(
            styleKey = styleCacheKey(voiceName, blendVoice, blendRatio),
            ttlTensor = ttlTensor,
            dpTensor = dpTensor
        )
    }

    private fun styleCacheKey(voiceName: String, blendVoice: String?, blendRatio: Float): String {
        val ratioPct = (blendRatio.coerceIn(0f, 1f) * 100f).toInt()
        return "$voiceName|${blendVoice?.trim().orEmpty()}|$ratioPct"
    }

    private fun flattenFloat3D(arr: JsonArray): FloatArray {
        val list = ArrayList<Float>(1024)
        for (b in arr) {
            for (r in b.jsonArray) {
                for (v in r.jsonArray) {
                    list.add(v.jsonPrimitive.float)
                }
            }
        }
        return list.toFloatArray()
    }

    private fun runInferenceLocked(
        rt: LoadedRuntime,
        style: LoadedStyle,
        textIds: LongArray,
        totalSteps: Int,
        speed: Float
    ): FloatArray? {
        val env = rt.env
        val seqLen = textIds.size
        val textMaskFlat = FloatArray(seqLen) { 1.0f }

        var textIdsTensor: OnnxTensor? = null
        var textMaskTensor: OnnxTensor? = null
        var dpResult: OrtSession.Result? = null
        var textEncResult: OrtSession.Result? = null
        var totalStepTensor: OnnxTensor? = null
        var finalLatentTensor: OnnxTensor? = null
        var vocoderResult: OrtSession.Result? = null

        try {
            textIdsTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(textIds), longArrayOf(1L, seqLen.toLong()))
            textMaskTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(textMaskFlat), longArrayOf(1L, 1L, seqLen.toLong()))

            dpResult = rt.dpSession.run(
                mapOf(
                    "text_ids" to textIdsTensor,
                    "style_dp" to style.dpTensor,
                    "text_mask" to textMaskTensor
                )
            )
            val durArr = extractFloat1D(dpResult.get(0).value)
            val durationSec = ((durArr.firstOrNull() ?: 0f) / speed).coerceIn(0.05f, 60f)

            textEncResult = rt.textEncSession.run(
                mapOf(
                    "text_ids" to textIdsTensor,
                    "style_ttl" to style.ttlTensor,
                    "text_mask" to textMaskTensor
                )
            )
            val textEmbTensor = textEncResult.get(0) as OnnxTensor

            val cfg = rt.config
            val chunkSize = cfg.baseChunkSize * cfg.chunkCompressFactor
            val wavLenTarget = (durationSec * cfg.sampleRate).toLong().coerceAtLeast(1L)
            val latentLen = ((wavLenTarget + chunkSize - 1L) / chunkSize).toInt().coerceAtLeast(1)
            val latentChannels = cfg.latentDim * cfg.chunkCompressFactor

            var xt = sampleNoisyLatent(latentChannels, latentLen)
            val latentMaskFlat = FloatArray(latentLen) { 1.0f }
            totalStepTensor = OnnxTensor.createTensor(env, floatArrayOf(totalSteps.toFloat()))

            for (step in 0 until totalSteps) {
                var currentStepTensor: OnnxTensor? = null
                var noisyLatentTensor: OnnxTensor? = null
                var latentMaskTensor: OnnxTensor? = null
                var stepTextMaskTensor: OnnxTensor? = null
                var vectorEstResult: OrtSession.Result? = null
                try {
                    currentStepTensor = OnnxTensor.createTensor(env, floatArrayOf(step.toFloat()))
                    noisyLatentTensor = OnnxTensor.createTensor(
                        env,
                        FloatBuffer.wrap(xt),
                        longArrayOf(1L, latentChannels.toLong(), latentLen.toLong())
                    )
                    latentMaskTensor = OnnxTensor.createTensor(
                        env,
                        FloatBuffer.wrap(latentMaskFlat),
                        longArrayOf(1L, 1L, latentLen.toLong())
                    )
                    stepTextMaskTensor = OnnxTensor.createTensor(
                        env,
                        FloatBuffer.wrap(textMaskFlat),
                        longArrayOf(1L, 1L, seqLen.toLong())
                    )
                    vectorEstResult = rt.vectorEstSession.run(
                        mapOf(
                            "noisy_latent" to noisyLatentTensor,
                            "text_emb" to textEmbTensor,
                            "style_ttl" to style.ttlTensor,
                            "latent_mask" to latentMaskTensor,
                            "text_mask" to stepTextMaskTensor,
                            "current_step" to currentStepTensor,
                            "total_step" to totalStepTensor
                        )
                    )
                    xt = extractFloat3DFlat(vectorEstResult.get(0).value, latentChannels, latentLen)
                } finally {
                    runCatching { currentStepTensor?.close() }
                    runCatching { noisyLatentTensor?.close() }
                    runCatching { latentMaskTensor?.close() }
                    runCatching { stepTextMaskTensor?.close() }
                    runCatching { vectorEstResult?.close() }
                }
            }

            finalLatentTensor = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(xt),
                longArrayOf(1L, latentChannels.toLong(), latentLen.toLong())
            )
            vocoderResult = rt.vocoderSession.run(mapOf("latent" to finalLatentTensor))
            val rawWav = extractFloat1D(vocoderResult.get(0).value)
            if (rawWav.isEmpty()) return null
            val outLen = min(rawWav.size, wavLenTarget.toInt()).coerceAtLeast(1)
            return if (outLen == rawWav.size) rawWav else rawWav.copyOf(outLen)
        } finally {
            runCatching { textIdsTensor?.close() }
            runCatching { textMaskTensor?.close() }
            runCatching { dpResult?.close() }
            runCatching { textEncResult?.close() }
            runCatching { totalStepTensor?.close() }
            runCatching { finalLatentTensor?.close() }
            runCatching { vocoderResult?.close() }
        }
    }

    private fun sampleNoisyLatent(channels: Int, latentLen: Int): FloatArray {
        val rng = Random()
        val flat = FloatArray(channels * latentLen)
        for (i in flat.indices) {
            val u1 = max(1e-10, rng.nextDouble())
            val u2 = rng.nextDouble()
            flat[i] = (sqrt(-2.0 * ln(u1)) * cos(2.0 * Math.PI * u2)).toFloat()
        }
        return flat
    }

    private fun extractFloat1D(value: Any?): FloatArray = when (value) {
        is FloatArray -> value
        is Array<*> -> (value.firstOrNull() as? FloatArray) ?: FloatArray(0)
        else -> FloatArray(0)
    }

    @Suppress("UNCHECKED_CAST")
    private fun extractFloat3DFlat(value: Any?, expectedChannels: Int, expectedLen: Int): FloatArray {
        val arr = value as? Array<Array<FloatArray>> ?: return FloatArray(expectedChannels * expectedLen)
        val batch0 = arr.firstOrNull() ?: return FloatArray(expectedChannels * expectedLen)
        val out = FloatArray(batch0.size * (batch0.firstOrNull()?.size ?: expectedLen))
        var offset = 0
        for (row in batch0) {
            System.arraycopy(row, 0, out, offset, row.size)
            offset += row.size
        }
        return out
    }

    private fun encodeTextToIds(rawText: String, lang: String, indexer: LongArray): LongArray {
        var text = Normalizer.normalize(rawText, Normalizer.Form.NFKD)
        text = removeEmojis(text)
        text = text
            .replace("–", "-")
            .replace("‑", "-")
            .replace("—", "-")
            .replace("_", " ")
            .replace("\u201C", "\"")
            .replace("\u201D", "\"")
            .replace("\u2018", "'")
            .replace("\u2019", "'")
            .replace("´", "'")
            .replace("`", "'")
            .replace("[", " ")
            .replace("]", " ")
            .replace("|", " ")
            .replace("/", " ")
            .replace("#", " ")
            .replace("→", " ")
            .replace("←", " ")
            .replace(Regex("""[♥☆♡©\\]"""), "")
            .replace("@", " at ")
            .replace(" ,", ",")
            .replace(" .", ".")
            .replace(" !", "!")
            .replace(" ?", "?")
            .replace(" ;", ";")
            .replace(" :", ":")
            .replace(" '", "'")
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (text.isEmpty()) return LongArray(0)
        if (!TRAILING_PUNCT_REGEX.matches(text)) {
            text += "."
        }
        val wrapped = "<$lang>$text</$lang>"
        val ids = ArrayList<Long>(wrapped.length)
        var i = 0
        while (i < wrapped.length) {
            val cp = wrapped.codePointAt(i)
            i += Character.charCount(cp)
            if (cp in indexer.indices && indexer[cp] >= 0L) {
                ids.add(indexer[cp])
            }
        }
        return ids.toLongArray()
    }

    private fun removeEmojis(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            val isEmoji = cp in 0x1F600..0x1F64F ||
                cp in 0x1F300..0x1F5FF ||
                cp in 0x1F680..0x1F6FF ||
                cp in 0x1F700..0x1FAFF ||
                cp in 0x2600..0x27BF ||
                cp in 0x1F1E6..0x1F1FF
            if (!isEmoji) {
                sb.appendCodePoint(cp)
            }
        }
        return sb.toString()
    }

    private fun writeWav16BitMono(outFile: File, samples: FloatArray, sampleRate: Int) {
        val normalized = normalizeWavSamples(samples)
        val dataByteLen = normalized.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataByteLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1.toShort()) // PCM format
            putShort(1.toShort()) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2) // Byte rate
            putShort(2.toShort()) // Block align
            putShort(16.toShort()) // Bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataByteLen)
        }.array()

        val pcmBuf = ByteBuffer.allocate(dataByteLen).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in normalized) {
            val clamped = (sample * 32767f).toInt().coerceIn(-32768, 32767)
            pcmBuf.putShort(clamped.toShort())
        }

        outFile.parentFile?.mkdirs()
        BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
            bos.write(header)
            bos.write(pcmBuf.array())
        }
    }

    companion object {
        private const val TAG = "SupertonicTtsEngine"
        private val INTRA_OP_THREADS: Int
            get() = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        private const val DEFAULT_STEPS = SupertonicTuningConfig.DEFAULT_STEPS
        private const val DEFAULT_SPEED = SupertonicTuningConfig.DEFAULT_SPEED
        private const val IDLE_UNLOAD_DELAY_MS = 180_000L
        private val TRAILING_PUNCT_REGEX = Regex(""".*[.!?;:,'"\u201C\u201D\u2018\u2019)\]}…。」』】〉》›»]$""")

        private val AVAILABLE_LANGS = setOf(
            "en", "ko", "ja", "ar", "bg", "cs", "da", "de", "el", "es", "et",
            "fi", "fr", "hi", "hr", "hu", "id", "it", "lt", "lv", "nl", "pl",
            "pt", "ro", "ru", "sk", "sl", "sv", "tr", "uk", "vi", "na"
        )

        internal fun blendStyleTensors(
            primary: FloatArray,
            secondary: FloatArray,
            ratio: Float,
            rowDim: Int = 0
        ): FloatArray {
            if (primary.size != secondary.size || primary.isEmpty()) return primary
            val alpha = ratio.coerceIn(0f, 1f)
            if (alpha <= 0.001f) return primary
            val inv = 1f - alpha
            val out = FloatArray(primary.size) { i -> inv * primary[i] + alpha * secondary[i] }

            if (rowDim > 0 && out.size % rowDim == 0) {
                val rows = out.size / rowDim
                for (r in 0 until rows) {
                    val base = r * rowDim
                    var primSq = 0.0
                    var secSq = 0.0
                    var outSq = 0.0
                    for (c in 0 until rowDim) {
                        val pv = primary[base + c].toDouble()
                        val sv = secondary[base + c].toDouble()
                        val ov = out[base + c].toDouble()
                        primSq += pv * pv
                        secSq += sv * sv
                        outSq += ov * ov
                    }
                    val targetNorm = inv * sqrt(primSq) + alpha * sqrt(secSq)
                    val outNorm = sqrt(outSq)
                    if (outNorm > 1e-8 && targetNorm > 1e-8) {
                        val scale = (targetNorm / outNorm).toFloat()
                        for (c in 0 until rowDim) {
                            out[base + c] *= scale
                        }
                    }
                }
            }
            return out
        }

        internal fun normalizeWavSamples(
            samples: FloatArray,
            targetPeak: Float = 0.88f,
            maxGain: Float = 4.0f
        ): FloatArray {
            if (samples.isEmpty()) return samples
            var peak = 0f
            for (s in samples) {
                if (s.isFinite()) {
                    val a = kotlin.math.abs(s)
                    if (a > peak) peak = a
                }
            }
            if (peak < 1e-5f) return samples
            val gain = when {
                peak > 0.98f -> targetPeak / peak
                peak < targetPeak -> min(maxGain, targetPeak / peak)
                else -> 1.0f
            }
            if (kotlin.math.abs(gain - 1.0f) < 0.01f) return samples
            return FloatArray(samples.size) { i ->
                val v = samples[i]
                if (v.isFinite()) (v * gain).coerceIn(-0.98f, 0.98f) else 0f
            }
        }
    }
}
