package com.ecosystemku.assistant.data.audio

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

data class PiperInferenceDefaults(
    val noiseScale: Float = 0.45f,
    val noiseScaleW: Float = 0.6f,
    val lengthScale: Float = 1.0f
)

/**
 * Validates extracted Piper VITS model assets (`rem_id.onnx`, `tokens.txt`, `espeak-ng-data/`)
 * and injects required sherpa-onnx ONNX `metadata_props` entries if the model was exported
 * directly from PyTorch without sherpa-onnx metadata (which otherwise causes sherpa-onnx C++
 * to call `exit(-1)` on Android).
 */
object LocalPiperOnnxMetadataHelper {
    private const val PROTO_MODEL_GRAPH_FIELD = 7
    private const val PROTO_MODEL_METADATA_FIELD = 14
    private const val WIRE_VARINT = 0
    private const val WIRE_64BIT = 1
    private const val WIRE_LENGTH_DELIMITED = 2
    private const val WIRE_32BIT = 5
    private const val STREAM_BUFFER_BYTES = 64 * 1024
    private const val MAX_META_ENTRY_BYTES = 1024 * 1024L

    private val CORE_ESPEAK_FILES = listOf("phontab", "phonindex", "phondata", "intonations")
    private val json = Json { ignoreUnknownKeys = true }

    private val ISO_LANGUAGE_NAMES = mapOf(
        "id" to "Indonesian",
        "in" to "Indonesian",
        "en" to "English",
        "ja" to "Japanese",
        "zh" to "Chinese",
        "ko" to "Korean",
        "ms" to "Malay"
    )

    fun prepareAndValidateForSherpa(modelDir: File): PiperInferenceDefaults {
        val missingAssets = LocalPiperZipExtractor.findMissingAssets(modelDir)
        if (missingAssets.isNotEmpty()) {
            throw IllegalStateException(
                "Model Piper lokal belum lengkap: ${missingAssets.joinToString(", ")}"
            )
        }

        val espeakDir = File(modelDir, LocalPiperZipExtractor.ESPEAK_DIRNAME)
        val missingEspeak = CORE_ESPEAK_FILES.filter { name ->
            val f = File(espeakDir, name)
            !f.isFile || f.length() <= 0L
        }
        if (missingEspeak.isNotEmpty()) {
            throw IllegalStateException(
                "Folder espeak-ng-data tidak lengkap (wajib ada: ${missingEspeak.joinToString(", ")})."
            )
        }

        val tokensFile = File(modelDir, LocalPiperZipExtractor.TOKENS_FILENAME)
        validateAndSanitizeTokensFile(tokensFile, dropMultiCodePointTokens = true)

        val idSidecar = resolveSidecarConfigForModel(
            modelDir = modelDir,
            modelFilename = LocalPiperZipExtractor.MODEL_FILENAME,
            defaultLanguageName = "Indonesian",
            defaultVoice = "id",
            allowWildcardFallback = true
        )
        val idOnnxFile = File(modelDir, LocalPiperZipExtractor.MODEL_FILENAME)
        ensureSherpaPiperMetadata(idOnnxFile, idSidecar.metadata)

        if (LocalPiperZipExtractor.hasEnglishAssets(modelDir)) {
            val enTokensFile = File(modelDir, LocalPiperZipExtractor.EN_TOKENS_FILENAME)
            validateAndSanitizeTokensFile(enTokensFile, dropMultiCodePointTokens = true)

            val enSidecar = resolveSidecarConfigForModel(
                modelDir = modelDir,
                modelFilename = LocalPiperZipExtractor.EN_MODEL_FILENAME,
                defaultLanguageName = "English",
                defaultVoice = "en-us",
                allowWildcardFallback = false
            )
            val enOnnxFile = File(modelDir, LocalPiperZipExtractor.EN_MODEL_FILENAME)
            ensureSherpaPiperMetadata(enOnnxFile, enSidecar.metadata)
        }

        return idSidecar.inference
    }

    fun resolveInferenceDefaults(modelDir: File, languageCode: String): PiperInferenceDefaults {
        val lang = TtsLanguagePreset.normalizeCode(languageCode)
        return if (lang == TtsLanguagePreset.ENGLISH && LocalPiperZipExtractor.hasEnglishAssets(modelDir)) {
            resolveSidecarConfigForModel(
                modelDir = modelDir,
                modelFilename = LocalPiperZipExtractor.EN_MODEL_FILENAME,
                defaultLanguageName = "English",
                defaultVoice = "en-us",
                allowWildcardFallback = false
            ).inference
        } else {
            resolveSidecarConfigForModel(
                modelDir = modelDir,
                modelFilename = LocalPiperZipExtractor.MODEL_FILENAME,
                defaultLanguageName = "Indonesian",
                defaultVoice = "id",
                allowWildcardFallback = true
            ).inference
        }
    }

    private const val MAX_DIPHTHONG_TOKEN_CODEPOINTS = 3

    internal fun validateAndSanitizeTokensFile(
        tokensFile: File,
        dropMultiCodePointTokens: Boolean = false
    ) {
        val fileName = tokensFile.name
        val rawText = tokensFile.readText(StandardCharsets.UTF_8)
        val cleanText = rawText.removePrefix("\uFEFF")
        val nonBlankLines = cleanText.lineSequence()
            .map { it.trimEnd('\r') }
            .filter { it.isNotBlank() }
            .toList()
        if (nonBlankLines.isEmpty()) {
            throw IllegalArgumentException("File $fileName kosong.")
        }

        val seenSymbols = HashSet<String>(nonBlankLines.size)
        var changed = cleanText != rawText ||
            rawText.contains('\r') ||
            cleanText.lineSequence().any { it.isBlank() }
        val normalizedLines = ArrayList<String>(nonBlankLines.size)

        for ((idx, rawLine) in nonBlankLines.withIndex()) {
            val line = rawLine.trimEnd()
            if (line != rawLine) changed = true
            val parts = line.trimStart().split(Regex("""\s+"""))
            val (symbol, idToken) = when (parts.size) {
                1 -> " " to parts[0]
                2 -> parts[0] to parts[1]
                else -> throw IllegalArgumentException(
                    "Format $fileName tidak valid pada baris ${idx + 1}."
                )
            }
            if (idToken.toIntOrNull() == null) {
                throw IllegalArgumentException(
                    "ID token tidak valid pada baris ${idx + 1} $fileName."
                )
            }
            val cpCount = symbol.codePointCount(0, symbol.length)
            if (symbol != "<BLNK>" && cpCount != 1) {
                // sherpa-onnx ReadTokens() exits immediately via SHERPA_ONNX_EXIT(-1) for any
                // non-<BLNK> token with u32string::size() != 1. Piper phonemization looks up each
                // char32_t codepoint individually using the 1-codepoint entries in phoneme_id_map,
                // so stripping 2-3 codepoint IPA diphthong aliases preserves full phoneme coverage.
                if (dropMultiCodePointTokens && cpCount in 2..MAX_DIPHTHONG_TOKEN_CODEPOINTS) {
                    changed = true
                    continue
                }
                throw IllegalArgumentException(
                    "Simbol token harus 1 karakter Unicode pada baris ${idx + 1} $fileName."
                )
            }
            if (!seenSymbols.add(symbol)) {
                throw IllegalArgumentException(
                    "Token duplikat '$symbol' ditemukan di $fileName."
                )
            }
            normalizedLines += if (symbol == " ") "  $idToken" else "$symbol $idToken"
        }

        for (required in listOf("_", "^", "$")) {
            if (required !in seenSymbols) {
                throw IllegalArgumentException(
                    "Token wajib '$required' tidak ditemukan di $fileName."
                )
            }
        }

        if (changed) {
            tokensFile.writeText(normalizedLines.joinToString("\n") + "\n", StandardCharsets.UTF_8)
        }
    }

    fun resolveLanguageCode(modelDir: File): String {
        val hasSidecar = File(modelDir, LocalPiperZipExtractor.MODEL_JSON_FILENAME).let {
            it.isFile && it.length() > 0L
        } || modelDir.listFiles()?.any {
            it.isFile &&
                it.name.endsWith(".onnx.json", ignoreCase = true) &&
                !it.name.equals(LocalPiperZipExtractor.EN_MODEL_JSON_FILENAME, ignoreCase = true) &&
                it.length() > 0L
        } == true

        val meta = if (hasSidecar) {
            resolveSidecarConfig(modelDir).metadata
        } else {
            val onnxFile = File(modelDir, LocalPiperZipExtractor.MODEL_FILENAME)
            if (onnxFile.isFile && onnxFile.length() > 0L) {
                runCatching { readOnnxMetadata(onnxFile) }.getOrDefault(emptyMap())
            } else {
                emptyMap()
            }
        }

        val voiceBase = meta["voice"]
            ?.trim()
            ?.split('-', '_')
            ?.firstOrNull()
            ?.lowercase()
            ?.takeIf { it.isNotEmpty() }
        if (voiceBase != null) {
            return if (voiceBase == "in") TtsLanguagePreset.INDONESIAN else voiceBase
        }

        val langName = meta["language"]?.trim().orEmpty()
        val matchedIso = ISO_LANGUAGE_NAMES.entries
            .firstOrNull { it.value.equals(langName, ignoreCase = true) }
            ?.key
        return when (matchedIso) {
            null -> TtsLanguagePreset.INDONESIAN
            "in" -> TtsLanguagePreset.INDONESIAN
            else -> matchedIso
        }
    }

    internal data class SidecarPiperConfig(
        val metadata: Map<String, String>,
        val inference: PiperInferenceDefaults
    )

    internal fun resolveSidecarConfig(modelDir: File): SidecarPiperConfig =
        resolveSidecarConfigForModel(
            modelDir = modelDir,
            modelFilename = LocalPiperZipExtractor.MODEL_FILENAME,
            defaultLanguageName = "Indonesian",
            defaultVoice = "id",
            allowWildcardFallback = true
        )

    internal fun resolveSidecarConfigForModel(
        modelDir: File,
        modelFilename: String,
        defaultLanguageName: String,
        defaultVoice: String,
        allowWildcardFallback: Boolean = false
    ): SidecarPiperConfig {
        val exactJson = File(modelDir, "$modelFilename.json")
        val candidates = if (allowWildcardFallback) {
            listOf(exactJson) + modelDir.listFiles()
                ?.filter {
                    it.isFile &&
                        it.name.endsWith(".onnx.json", ignoreCase = true) &&
                        !it.name.equals(LocalPiperZipExtractor.EN_MODEL_JSON_FILENAME, ignoreCase = true)
                }
                .orEmpty()
        } else {
            listOf(exactJson)
        }
        val jsonFile = candidates.firstOrNull { it.isFile && it.length() > 0L }

        var sampleRate = 22050
        var numSpeakers = 1
        var languageName = defaultLanguageName
        var voice = defaultVoice
        var noiseScale = 0.45f
        var noiseScaleW = 0.6f
        var lengthScale = 1.0f

        if (jsonFile != null) {
            runCatching {
                val root = json.parseToJsonElement(jsonFile.readText(StandardCharsets.UTF_8)).jsonObject
                val audioObj = root["audio"] as? JsonObject
                val rawRate = (audioObj?.get("sample_rate") as? JsonPrimitive)?.intOrNull
                if (rawRate != null && rawRate > 0) {
                    sampleRate = if (rawRate == 22500) 22050 else rawRate
                }
                val rawSpeakers = (root["num_speakers"] as? JsonPrimitive)?.intOrNull
                if (rawSpeakers != null && rawSpeakers >= 0) {
                    numSpeakers = rawSpeakers
                }
                val langObj = root["language"] as? JsonObject
                val langCode = (langObj?.get("code") as? JsonPrimitive)?.content?.trim().orEmpty()
                val langEnglish = (langObj?.get("name_english") as? JsonPrimitive)?.content?.trim().orEmpty()
                if (langEnglish.isNotEmpty()) {
                    languageName = langEnglish
                } else if (langCode.isNotEmpty()) {
                    val baseCode = langCode.split('_', '-').first().lowercase()
                    languageName = ISO_LANGUAGE_NAMES[baseCode] ?: langCode
                }
                val espeakObj = root["espeak"] as? JsonObject
                val explicitLangCode = (root["lang_code"] as? JsonPrimitive)?.content?.trim().orEmpty()
                val espeakVoice = (espeakObj?.get("voice") as? JsonPrimitive)?.content?.trim().orEmpty()
                voice = explicitLangCode.ifBlank { espeakVoice }.ifBlank { langCode.ifBlank { defaultVoice } }

                val infObj = root["inference"] as? JsonObject
                (infObj?.get("noise_scale") as? JsonPrimitive)?.doubleOrNull
                    ?.toFloat()
                    ?.takeIf { it in 0.05f..2.0f }
                    ?.let { noiseScale = it }
                (infObj?.get("noise_w") as? JsonPrimitive)?.doubleOrNull
                    ?.toFloat()
                    ?.takeIf { it in 0.05f..2.0f }
                    ?.let { noiseScaleW = it }
                (infObj?.get("length_scale") as? JsonPrimitive)?.doubleOrNull
                    ?.toFloat()
                    ?.takeIf { it in 0.25f..3.0f }
                    ?.let { lengthScale = it }
            }
        }

        val metadata = linkedMapOf(
            "model_type" to "vits",
            "comment" to "piper",
            "language" to languageName,
            "voice" to voice,
            "has_espeak" to "1",
            "add_blank" to "1",
            "n_speakers" to numSpeakers.toString(),
            "sample_rate" to sampleRate.toString()
        )
        return SidecarPiperConfig(
            metadata = metadata,
            inference = PiperInferenceDefaults(
                noiseScale = noiseScale,
                noiseScaleW = noiseScaleW,
                lengthScale = lengthScale
            )
        )
    }

    internal fun readOnnxMetadata(onnxFile: File): Map<String, String> {
        val meta = linkedMapOf<String, String>()
        var sawGraph = false
        try {
            RandomAccessFile(onnxFile, "r").use { raf ->
                val fileLen = raf.length()
                if (fileLen <= 0L) {
                    throw IllegalArgumentException("File model ${onnxFile.name} kosong.")
                }
                while (raf.filePointer < fileLen) {
                    val tag = readVarintOrEof(raf) ?: break
                    val fieldNumber = (tag ushr 3).toInt()
                    val wireType = (tag and 0x7L).toInt()
                    when (wireType) {
                        WIRE_VARINT -> readVarintOrEof(raf)
                            ?: throw EOFException("Varint ONNX terpotong pada field $fieldNumber")
                        WIRE_64BIT -> skipExact(raf, 8L, fileLen)
                        WIRE_32BIT -> skipExact(raf, 4L, fileLen)
                        WIRE_LENGTH_DELIMITED -> {
                            val len = readVarintOrEof(raf)
                                ?: throw EOFException("Panjang field ONNX terpotong")
                            if (len < 0L || raf.filePointer + len > fileLen) {
                                throw IllegalArgumentException("Header protobuf ${onnxFile.name} rusak atau tidak lengkap.")
                            }
                            if (fieldNumber == PROTO_MODEL_GRAPH_FIELD) {
                                sawGraph = true
                            }
                            if (fieldNumber == PROTO_MODEL_METADATA_FIELD && len <= MAX_META_ENTRY_BYTES) {
                                val bytes = ByteArray(len.toInt())
                                raf.readFully(bytes)
                                decodeStringEntry(bytes)?.let { (k, v) -> meta[k] = v }
                            } else {
                                raf.seek(raf.filePointer + len)
                            }
                        }
                        else -> throw IllegalArgumentException(
                            "File ${onnxFile.name} bukan model ONNX protobuf yang valid."
                        )
                    }
                }
            }
        } catch (e: EOFException) {
            throw IllegalArgumentException("Header protobuf ${onnxFile.name} rusak atau tidak lengkap.", e)
        }
        if (!sawGraph) {
            throw IllegalArgumentException(
                "File ${onnxFile.name} tidak memiliki struktur graph ONNX yang valid."
            )
        }
        return meta
    }

    internal fun ensureSherpaPiperMetadata(onnxFile: File, defaults: Map<String, String>): Boolean {
        val existing = readOnnxMetadata(onnxFile)
        if (hasRequiredSherpaPiperMetadata(existing)) {
            return false
        }

        val merged = LinkedHashMap<String, String>(existing.size + defaults.size)
        merged.putAll(existing)
        if ((merged["model_type"] ?: "").isBlank()) {
            merged["model_type"] = defaults["model_type"] ?: "vits"
        }
        val existingComment = merged["comment"].orEmpty()
        if (!existingComment.contains("piper") &&
            !existingComment.contains("coqui") &&
            !existingComment.contains("icefall")
        ) {
            merged["comment"] = defaults["comment"] ?: "piper"
        }
        if ((merged["language"] ?: "").isBlank()) {
            merged["language"] = defaults["language"] ?: "Indonesian"
        }
        if ((merged["voice"] ?: "").isBlank()) {
            merged["voice"] = defaults["voice"] ?: "id"
        }
        if ((merged["has_espeak"] ?: "").isBlank()) {
            merged["has_espeak"] = defaults["has_espeak"] ?: "1"
        }
        if ((merged["add_blank"] ?: "").isBlank()) {
            merged["add_blank"] = defaults["add_blank"] ?: "1"
        }
        val existingSpeakers = merged["n_speakers"]?.toIntOrNull()
        if (existingSpeakers == null || existingSpeakers < 0) {
            merged["n_speakers"] = defaults["n_speakers"] ?: "1"
        }
        val existingRate = merged["sample_rate"]?.toIntOrNull()
        if (existingRate == null || existingRate <= 0) {
            merged["sample_rate"] = defaults["sample_rate"] ?: "22050"
        }

        rewriteOnnxWithMetadata(onnxFile, merged)
        return true
    }

    private fun hasRequiredSherpaPiperMetadata(meta: Map<String, String>): Boolean {
        val sampleRate = meta["sample_rate"]?.toIntOrNull() ?: return false
        if (sampleRate <= 0) return false
        val numSpeakers = meta["n_speakers"]?.toIntOrNull() ?: return false
        if (numSpeakers < 0) return false
        if (meta["language"].isNullOrBlank()) return false
        if (meta["voice"].isNullOrBlank()) return false
        if (meta["add_blank"].isNullOrBlank()) return false
        val comment = meta["comment"].orEmpty()
        return comment.contains("piper") || comment.contains("coqui") || comment.contains("icefall")
    }

    private fun rewriteOnnxWithMetadata(onnxFile: File, metadata: Map<String, String>) {
        val parent = onnxFile.parentFile ?: throw IllegalStateException("Direktori model tidak ditemukan.")
        val tmpFile = File(parent, ".${onnxFile.name}.meta_${System.currentTimeMillis()}.tmp")
        val backupFile = File(parent, ".${onnxFile.name}.bak_${System.currentTimeMillis()}")
        var movedOld = false

        try {
            RandomAccessFile(onnxFile, "r").use { raf ->
                val fileLen = raf.length()
                val copyBuf = ByteArray(STREAM_BUFFER_BYTES)
                BufferedOutputStream(FileOutputStream(tmpFile), STREAM_BUFFER_BYTES).use { out ->
                    while (raf.filePointer < fileLen) {
                        val fieldStart = raf.filePointer
                        val tag = readVarintOrEof(raf) ?: break
                        val fieldNumber = (tag ushr 3).toInt()
                        val wireType = (tag and 0x7L).toInt()
                        when (wireType) {
                            WIRE_VARINT -> readVarintOrEof(raf)
                                ?: throw EOFException("Varint ONNX terpotong")
                            WIRE_64BIT -> skipExact(raf, 8L, fileLen)
                            WIRE_32BIT -> skipExact(raf, 4L, fileLen)
                            WIRE_LENGTH_DELIMITED -> {
                                val len = readVarintOrEof(raf)
                                    ?: throw EOFException("Panjang field ONNX terpotong")
                                skipExact(raf, len, fileLen)
                            }
                            else -> throw IllegalArgumentException("Wire type protobuf ONNX tidak valid: $wireType")
                        }
                        val fieldEnd = raf.filePointer
                        if (fieldNumber != PROTO_MODEL_METADATA_FIELD) {
                            raf.seek(fieldStart)
                            copyRange(raf, out, fieldEnd - fieldStart, copyBuf)
                        }
                    }

                    for ((key, value) in metadata) {
                        val entryBytes = encodeStringEntry(key, value)
                        writeVarint(out, ((PROTO_MODEL_METADATA_FIELD shl 3) or WIRE_LENGTH_DELIMITED).toLong())
                        writeVarint(out, entryBytes.size.toLong())
                        out.write(entryBytes)
                    }
                    out.flush()
                }
            }

            if (onnxFile.renameTo(backupFile)) {
                movedOld = true
            } else if (!onnxFile.delete()) {
                throw IllegalStateException("Gagal memperbarui file model ${onnxFile.name}.")
            }

            if (!tmpFile.renameTo(onnxFile)) {
                tmpFile.copyTo(onnxFile, overwrite = true)
            }
            if (movedOld) {
                backupFile.delete()
            }
        } catch (t: Throwable) {
            if (movedOld && backupFile.exists() && !onnxFile.exists()) {
                backupFile.renameTo(onnxFile)
            }
            throw t
        } finally {
            tmpFile.delete()
            if (backupFile.exists() && onnxFile.exists()) {
                backupFile.delete()
            }
        }
    }

    private fun copyRange(
        raf: RandomAccessFile,
        out: BufferedOutputStream,
        totalBytes: Long,
        buf: ByteArray
    ) {
        var remaining = totalBytes
        while (remaining > 0L) {
            val chunk = minOf(remaining, buf.size.toLong()).toInt()
            raf.readFully(buf, 0, chunk)
            out.write(buf, 0, chunk)
            remaining -= chunk.toLong()
        }
    }

    private fun decodeStringEntry(bytes: ByteArray): Pair<String, String>? {
        var pos = 0
        var key = ""
        var value = ""
        while (pos < bytes.size) {
            val (tag, nextPos) = readVarintFromBytes(bytes, pos)
            pos = nextPos
            val field = (tag ushr 3).toInt()
            val wire = (tag and 0x7L).toInt()
            when (wire) {
                WIRE_LENGTH_DELIMITED -> {
                    val (len, p2) = readVarintFromBytes(bytes, pos)
                    val endPos = p2 + len.toInt()
                    if (len < 0L || endPos > bytes.size) return null
                    val str = String(bytes, p2, len.toInt(), StandardCharsets.UTF_8)
                    if (field == 1) key = str else if (field == 2) value = str
                    pos = endPos
                }
                WIRE_VARINT -> pos = readVarintFromBytes(bytes, pos).second
                WIRE_64BIT -> pos += 8
                WIRE_32BIT -> pos += 4
                else -> return null
            }
        }
        return if (key.isNotEmpty()) key to value else null
    }

    private fun encodeStringEntry(key: String, value: String): ByteArray {
        val baos = ByteArrayOutputStream(key.length + value.length + 8)
        val keyBytes = key.toByteArray(StandardCharsets.UTF_8)
        baos.write((1 shl 3) or WIRE_LENGTH_DELIMITED)
        writeVarint(baos, keyBytes.size.toLong())
        baos.write(keyBytes)

        val valBytes = value.toByteArray(StandardCharsets.UTF_8)
        baos.write((2 shl 3) or WIRE_LENGTH_DELIMITED)
        writeVarint(baos, valBytes.size.toLong())
        baos.write(valBytes)
        return baos.toByteArray()
    }

    private fun readVarintOrEof(raf: RandomAccessFile): Long? {
        val first = raf.read()
        if (first == -1) return null
        var result = (first and 0x7F).toLong()
        var shift = 7
        var b = first
        while ((b and 0x80) != 0) {
            if (shift >= 64) throw IllegalArgumentException("Varint ONNX melebihi 64 bit")
            b = raf.read()
            if (b == -1) throw EOFException("EOF di tengah varint ONNX")
            result = result or ((b and 0x7F).toLong() shl shift)
            shift += 7
        }
        return result
    }

    private fun readVarintFromBytes(bytes: ByteArray, start: Int): Pair<Long, Int> {
        var pos = start
        var result = 0L
        var shift = 0
        while (pos < bytes.size) {
            val b = bytes[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result to pos
            shift += 7
            if (shift >= 64) break
        }
        throw IllegalArgumentException("Varint protobuf tidak valid")
    }

    private fun skipExact(raf: RandomAccessFile, count: Long, fileLen: Long) {
        if (count < 0L || raf.filePointer + count > fileLen) {
            throw EOFException("Field protobuf ONNX melewati akhir file")
        }
        raf.seek(raf.filePointer + count)
    }

    private fun writeVarint(out: java.io.OutputStream, value: Long) {
        var v = value
        while (true) {
            if ((v and 0x7FL.inv()) == 0L) {
                out.write(v.toInt())
                return
            }
            out.write(((v.toInt() and 0x7F) or 0x80))
            v = v ushr 7
        }
    }
}
