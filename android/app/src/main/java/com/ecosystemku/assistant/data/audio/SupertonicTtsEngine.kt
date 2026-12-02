package com.ecosystemku.assistant.data.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.util.JsonReader
import android.util.JsonToken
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
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.text.Normalizer
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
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
    private val idleScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var idleUnloadJob: Job? = null
    private var runtime: LoadedRuntime? = null
    @Volatile
    private var keepWarm: Boolean = false

    fun isModelAvailable(): Boolean = modelManager.isInstalledFast()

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
        voiceName: String = modelManager.getSelectedVoiceFast(),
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
        voiceName: String = modelManager.getSelectedVoiceFast(),
        lang: String = "id",
        totalSteps: Int = DEFAULT_STEPS,
        speed: Float = DEFAULT_SPEED,
        blendVoice: String? = null,
        blendRatio: Float = 0f
    ): Boolean {
        val bytes = synthesizeChunkToWavBytes(
            text = text,
            voiceName = voiceName,
            lang = lang,
            totalSteps = totalSteps,
            speed = speed,
            blendVoice = blendVoice,
            blendRatio = blendRatio
        ) ?: return false
        return withContext(Dispatchers.IO) {
            runCatching {
                outFile.parentFile?.mkdirs()
                outFile.writeBytes(bytes)
                true
            }.getOrDefault(false)
        }
    }

    suspend fun synthesizeChunkToWavBytes(
        text: String,
        voiceName: String = modelManager.getSelectedVoiceFast(),
        lang: String = "id",
        totalSteps: Int = DEFAULT_STEPS,
        speed: Float = DEFAULT_SPEED,
        blendVoice: String? = null,
        blendRatio: Float = 0f
    ): ByteArray? = withContext(Dispatchers.Default) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return@withContext null

        mutex.withLock {
            idleUnloadJob?.cancel()
            val rt = runCatching {
                ensureLoadedLocked(voiceName, blendVoice, blendRatio)
            }.getOrElse { err ->
                Log.e(TAG, "Failed to load Supertonic ONNX runtime", err)
                return@withLock null
            }
            val style = rt.style ?: return@withLock null

            val wavBytes = runCatching {
                val safeLang = if (lang in AVAILABLE_LANGS) lang else "na"
                val textIds = encodeTextToIds(cleanText, safeLang, rt.indexer)
                if (textIds.isEmpty()) return@runCatching null

                val wavSamples = runInferenceLocked(
                    rt = rt,
                    style = style,
                    textIds = textIds,
                    totalSteps = totalSteps.coerceIn(SupertonicTuningConfig.MIN_STEPS, SupertonicTuningConfig.MAX_STEPS),
                    speed = speed.coerceIn(0.6f, 1.6f)
                ) ?: return@runCatching null

                encodeWav16BitMonoBytes(wavSamples, rt.config.sampleRate)
            }.getOrElse { err ->
                Log.e(TAG, "Supertonic ONNX inference error", err)
                null
            }

            scheduleIdleUnloadLocked()
            wavBytes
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
        val ortCache = modelManager.ortCacheDir.apply { mkdirs() }
        val config = loadConfig(File(root, "tts.json"))
        val indexer = loadIndexer(File(root, "unicode_indexer.json"))
        val env = OrtEnvironment.getEnvironment()

        val dpSession = createModelSession(env, File(root, "duration_predictor.onnx"), File(ortCache, "duration_predictor.ort.onnx"))
        val textEncSession = createModelSession(env, File(root, "text_encoder.onnx"), File(ortCache, "text_encoder.ort.onnx"))
        val vectorEstSession = createModelSession(env, File(root, "vector_estimator.onnx"), File(ortCache, "vector_estimator.ort.onnx"))
        val vocoderSession = createModelSession(env, File(root, "vocoder.onnx"), File(ortCache, "vocoder.ort.onnx"))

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

    private fun createModelSession(env: OrtEnvironment, modelFile: File, cacheFile: File): OrtSession {
        val cacheReady = cacheFile.isFile && cacheFile.length() > 0L && cacheFile.lastModified() >= modelFile.lastModified()
        if (cacheReady) {
            val loadedCached = runCatching {
                val opts = buildSessionOptions(
                    optLevel = OrtSession.SessionOptions.OptLevel.NO_OPT,
                    optimizedOutPath = null
                )
                try {
                    env.createSession(cacheFile.absolutePath, opts)
                } finally {
                    runCatching { opts.close() }
                }
            }.getOrNull()
            if (loadedCached != null) return loadedCached
            runCatching { cacheFile.delete() }
        }

        val savedAndLoaded = runCatching {
            val opts = buildSessionOptions(
                optLevel = OrtSession.SessionOptions.OptLevel.ALL_OPT,
                optimizedOutPath = cacheFile.absolutePath
            )
            try {
                env.createSession(modelFile.absolutePath, opts)
            } finally {
                runCatching { opts.close() }
            }
        }.getOrNull()
        if (savedAndLoaded != null) return savedAndLoaded

        runCatching { cacheFile.delete() }
        val fallbackOpts = buildSessionOptions(
            optLevel = OrtSession.SessionOptions.OptLevel.ALL_OPT,
            optimizedOutPath = null
        )
        return try {
            env.createSession(modelFile.absolutePath, fallbackOpts)
        } finally {
            runCatching { fallbackOpts.close() }
        }
    }

    private fun buildSessionOptions(
        optLevel: OrtSession.SessionOptions.OptLevel,
        optimizedOutPath: String?
    ): OrtSession.SessionOptions {
        return OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(INTRA_OP_THREADS)
            setInterOpNumThreads(1)
            setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL)
            setOptimizationLevel(optLevel)
            addConfigEntry("session.intra_op.allow_spinning", "0")
            if (!optimizedOutPath.isNullOrBlank()) {
                setOptimizedModelFilePath(optimizedOutPath)
            }
        }
    }

    private fun loadConfig(file: File): SupertonicConfig {
        var sampleRate = 44100
        var baseChunkSize = 512
        var chunkCompressFactor = 6
        var latentDim = 24
        JsonReader(file.bufferedReader(Charsets.UTF_8)).use { reader ->
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "ae" -> {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "sample_rate" -> sampleRate = reader.nextInt()
                                "base_chunk_size" -> baseChunkSize = reader.nextInt()
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                    }
                    "ttl" -> {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "chunk_compress_factor" -> chunkCompressFactor = reader.nextInt()
                                "latent_dim" -> latentDim = reader.nextInt()
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
        }
        return SupertonicConfig(
            sampleRate = sampleRate,
            baseChunkSize = baseChunkSize,
            chunkCompressFactor = chunkCompressFactor,
            latentDim = latentDim
        )
    }

    private fun loadIndexer(file: File): LongArray {
        val list = ArrayList<Long>(65536)
        JsonReader(file.bufferedReader(Charsets.UTF_8)).use { reader ->
            reader.beginArray()
            while (reader.hasNext()) {
                if (reader.peek() == JsonToken.NULL) {
                    reader.nextNull()
                    list.add(-1L)
                } else {
                    list.add(reader.nextLong())
                }
            }
            reader.endArray()
        }
        return list.toLongArray()
    }

    private data class ParsedStyleData(
        val resolvedName: String,
        val ttlDims: LongArray,
        val ttlFlat: FloatArray,
        val dpDims: LongArray,
        val dpFlat: FloatArray
    )

    private fun parseStyleFile(styleFile: File): ParsedStyleData {
        var ttlDims = LongArray(0)
        var ttlFlat = FloatArray(0)
        var dpDims = LongArray(0)
        var dpFlat = FloatArray(0)
        JsonReader(styleFile.bufferedReader(Charsets.UTF_8)).use { reader ->
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "style_ttl" -> {
                        val (dims, data) = parseStyleTensorObject(reader)
                        ttlDims = dims
                        ttlFlat = data
                    }
                    "style_dp" -> {
                        val (dims, data) = parseStyleTensorObject(reader)
                        dpDims = dims
                        dpFlat = data
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
        }
        return ParsedStyleData(
            resolvedName = styleFile.name.removeSuffix(".json"),
            ttlDims = ttlDims,
            ttlFlat = ttlFlat,
            dpDims = dpDims,
            dpFlat = dpFlat
        )
    }

    private fun parseStyleTensorObject(reader: JsonReader): Pair<LongArray, FloatArray> {
        var dims = LongArray(0)
        var data = FloatArray(0)
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "dims" -> {
                    val d = ArrayList<Long>(4)
                    reader.beginArray()
                    while (reader.hasNext()) {
                        d.add(reader.nextLong())
                    }
                    reader.endArray()
                    dims = d.toLongArray()
                }
                "data" -> {
                    val vals = ArrayList<Float>(1024)
                    reader.beginArray()
                    while (reader.hasNext()) {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                vals.add(reader.nextDouble().toFloat())
                            }
                            reader.endArray()
                        }
                        reader.endArray()
                    }
                    reader.endArray()
                    data = vals.toFloatArray()
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return dims to data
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
        var latentMaskTensor: OnnxTensor? = null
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
            val dpFb = (dpResult.get(0) as? OnnxTensor)?.floatBuffer
            val firstDur = if (dpFb != null && dpFb.hasRemaining()) {
                dpFb.get()
            } else {
                extractFloat1D(dpResult.get(0).value).firstOrNull() ?: 0f
            }
            val durationSec = (firstDur / speed).coerceIn(0.05f, 60f)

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
            val latentShape = longArrayOf(1L, latentChannels.toLong(), latentLen.toLong())

            var xt = sampleNoisyLatent(latentChannels, latentLen)
            val xtDirectBuf = ByteBuffer
                .allocateDirect(xt.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            val latentMaskFlat = FloatArray(latentLen) { 1.0f }
            latentMaskTensor = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(latentMaskFlat),
                longArrayOf(1L, 1L, latentLen.toLong())
            )
            totalStepTensor = OnnxTensor.createTensor(env, floatArrayOf(totalSteps.toFloat()))

            for (step in 0 until totalSteps) {
                var currentStepTensor: OnnxTensor? = null
                var noisyLatentTensor: OnnxTensor? = null
                var vectorEstResult: OrtSession.Result? = null
                try {
                    currentStepTensor = OnnxTensor.createTensor(env, floatArrayOf(step.toFloat()))
                    xtDirectBuf.clear()
                    xtDirectBuf.put(xt)
                    xtDirectBuf.flip()
                    noisyLatentTensor = OnnxTensor.createTensor(env, xtDirectBuf, latentShape)
                    vectorEstResult = rt.vectorEstSession.run(
                        mapOf(
                            "noisy_latent" to noisyLatentTensor,
                            "text_emb" to textEmbTensor,
                            "style_ttl" to style.ttlTensor,
                            "latent_mask" to latentMaskTensor,
                            "text_mask" to textMaskTensor,
                            "current_step" to currentStepTensor,
                            "total_step" to totalStepTensor
                        )
                    )
                    val outFb = (vectorEstResult.get(0) as? OnnxTensor)?.floatBuffer
                    if (outFb != null && outFb.remaining() == xt.size) {
                        outFb.get(xt)
                    } else {
                        xt = extractFloat3DFlat(vectorEstResult.get(0).value, latentChannels, latentLen)
                    }
                } finally {
                    runCatching { currentStepTensor?.close() }
                    runCatching { noisyLatentTensor?.close() }
                    runCatching { vectorEstResult?.close() }
                }
            }

            xtDirectBuf.clear()
            xtDirectBuf.put(xt)
            xtDirectBuf.flip()
            finalLatentTensor = OnnxTensor.createTensor(env, xtDirectBuf, latentShape)
            vocoderResult = rt.vocoderSession.run(mapOf("latent" to finalLatentTensor))
            val vocFb = (vocoderResult.get(0) as? OnnxTensor)?.floatBuffer
            val rawWav = if (vocFb != null && vocFb.remaining() > 0) {
                FloatArray(vocFb.remaining()).also { vocFb.get(it) }
            } else {
                extractFloat1D(vocoderResult.get(0).value)
            }
            if (rawWav.isEmpty()) return null
            val outLen = min(rawWav.size, wavLenTarget.toInt()).coerceAtLeast(1)
            return if (outLen == rawWav.size) rawWav else rawWav.copyOf(outLen)
        } finally {
            runCatching { textIdsTensor?.close() }
            runCatching { textMaskTensor?.close() }
            runCatching { dpResult?.close() }
            runCatching { textEncResult?.close() }
            runCatching { latentMaskTensor?.close() }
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
            .replace(SPECIAL_SYMBOLS_REGEX, "")
            .replace("@", " at ")
            .replace(" ,", ",")
            .replace(" .", ".")
            .replace(" !", "!")
            .replace(" ?", "?")
            .replace(" ;", ";")
            .replace(" :", ":")
            .replace(" '", "'")
            .replace(WHITESPACE_REGEX, " ")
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
            val isEmoji = cp == 0x200D ||
                cp == 0xFE0F ||
                cp in 0x2300..0x23FF ||
                cp in 0x2600..0x27BF ||
                cp in 0x2B00..0x2BFF ||
                cp in 0x1F1E6..0x1F1FF ||
                cp in 0x1F300..0x1F5FF ||
                cp in 0x1F600..0x1F64F ||
                cp in 0x1F680..0x1F6FF ||
                cp in 0x1F700..0x1FAFF
            if (!isEmoji) {
                sb.appendCodePoint(cp)
            }
        }
        return sb.toString()
    }

    companion object {
        private const val TAG = "SupertonicTtsEngine"
        private val INTRA_OP_THREADS: Int
            get() = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        private const val DEFAULT_STEPS = SupertonicTuningConfig.DEFAULT_STEPS
        private const val DEFAULT_SPEED = SupertonicTuningConfig.DEFAULT_SPEED
        private const val IDLE_UNLOAD_DELAY_MS = 180_000L
        private val TRAILING_PUNCT_REGEX = Regex(""".*[.!?;:,'"\u201C\u201D\u2018\u2019)\]}…。」』】〉》›»]$""")
        private val SPECIAL_SYMBOLS_REGEX = Regex("""[♥☆♡©\\]""")
        private val WHITESPACE_REGEX = Regex("""\s+""")

        internal fun encodeWav16BitMonoBytes(samples: FloatArray, sampleRate: Int): ByteArray {
            val processed = postProcessWavSamples(samples, sampleRate)
            val dataByteLen = processed.size * 2
            val out = ByteArray(44 + dataByteLen)
            val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            buf.put('R'.code.toByte())
            buf.put('I'.code.toByte())
            buf.put('F'.code.toByte())
            buf.put('F'.code.toByte())
            buf.putInt(36 + dataByteLen)
            buf.put('W'.code.toByte())
            buf.put('A'.code.toByte())
            buf.put('V'.code.toByte())
            buf.put('E'.code.toByte())
            buf.put('f'.code.toByte())
            buf.put('m'.code.toByte())
            buf.put('t'.code.toByte())
            buf.put(' '.code.toByte())
            buf.putInt(16)
            buf.putShort(1.toShort())
            buf.putShort(1.toShort())
            buf.putInt(sampleRate)
            buf.putInt(sampleRate * 2)
            buf.putShort(2.toShort())
            buf.putShort(16.toShort())
            buf.put('d'.code.toByte())
            buf.put('a'.code.toByte())
            buf.put('t'.code.toByte())
            buf.put('a'.code.toByte())
            buf.putInt(dataByteLen)
            for (sample in processed) {
                val clamped = (sample * 32767f).toInt().coerceIn(-32768, 32767)
                buf.putShort(clamped.toShort())
            }
            return out
        }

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

        internal fun postProcessWavSamples(
            samples: FloatArray,
            sampleRate: Int,
            targetRms: Float = 0.16f,
            maxGain: Float = 3.5f
        ): FloatArray {
            if (samples.isEmpty()) return samples
            val silenceThresh = 0.004f
            var firstActive = -1
            var lastActive = -1
            for (i in samples.indices) {
                val s = samples[i]
                if (!s.isNaN() && !s.isInfinite() && abs(s) >= silenceThresh) {
                    if (firstActive == -1) firstActive = i
                    lastActive = i
                }
            }
            if (firstActive == -1) return samples

            val padSamples = (sampleRate * 0.04f).toInt().coerceAtLeast(0)
            val start = max(0, firstActive - padSamples)
            val end = min(samples.lastIndex, lastActive + padSamples)
            val outLen = end - start + 1

            var sumSq = 0.0
            var activeCount = 0
            for (i in firstActive..lastActive) {
                val s = samples[i]
                if (!s.isNaN() && !s.isInfinite()) {
                    sumSq += s.toDouble() * s.toDouble()
                    activeCount++
                }
            }
            val rms = if (activeCount > 0) sqrt(sumSq / activeCount).toFloat() else 0f
            val gain = if (rms > 1e-5f) (targetRms / rms).coerceIn(0.25f, maxGain) else 1.0f

            val out = FloatArray(outLen) { idx ->
                val v = samples[start + idx]
                if (!v.isNaN() && !v.isInfinite()) (v * gain).coerceIn(-0.92f, 0.92f) else 0f
            }

            val fadeSamples = min(outLen / 4, (sampleRate * 0.004f).toInt().coerceAtLeast(1))
            if (fadeSamples > 0 && outLen > fadeSamples * 2) {
                for (i in 0 until fadeSamples) {
                    val ratio = i.toFloat() / fadeSamples.toFloat()
                    out[i] *= ratio
                    out[outLen - 1 - i] *= ratio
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
                if (!s.isNaN() && !s.isInfinite()) {
                    val a = abs(s)
                    if (a > peak) peak = a
                }
            }
            if (peak < 1e-5f) return samples
            val gain = when {
                peak > 0.98f -> targetPeak / peak
                peak < targetPeak -> min(maxGain, targetPeak / peak)
                else -> 1.0f
            }
            if (abs(gain - 1.0f) < 0.01f) return samples
            return FloatArray(samples.size) { i ->
                val v = samples[i]
                if (!v.isNaN() && !v.isInfinite()) (v * gain).coerceIn(-0.98f, 0.98f) else 0f
            }
        }
    }
}
