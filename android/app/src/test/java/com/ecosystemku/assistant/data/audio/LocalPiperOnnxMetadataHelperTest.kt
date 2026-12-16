package com.ecosystemku.assistant.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets

class LocalPiperOnnxMetadataHelperTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun writeVarint(out: ByteArrayOutputStream, value: Long) {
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

    private fun buildMinimalOnnxModelBytes(includeSampleMeta: Boolean = false): ByteArray {
        val out = ByteArrayOutputStream()
        // field 1 (ir_version = 8), wire type 0
        writeVarint(out, (1 shl 3).toLong())
        writeVarint(out, 8L)
        // field 2 (producer_name = "pytorch"), wire type 2
        val producer = "pytorch".toByteArray(StandardCharsets.UTF_8)
        writeVarint(out, ((2 shl 3) or 2).toLong())
        writeVarint(out, producer.size.toLong())
        out.write(producer)
        // field 7 (graph), wire type 2
        val dummyGraph = byteArrayOf(0x0A, 0x05, 0x67, 0x72, 0x61, 0x70, 0x68)
        writeVarint(out, ((7 shl 3) or 2).toLong())
        writeVarint(out, dummyGraph.size.toLong())
        out.write(dummyGraph)
        if (includeSampleMeta) {
            val k = "custom_key".toByteArray(StandardCharsets.UTF_8)
            val v = "custom_val".toByteArray(StandardCharsets.UTF_8)
            val entry = ByteArrayOutputStream()
            writeVarint(entry, ((1 shl 3) or 2).toLong())
            writeVarint(entry, k.size.toLong())
            entry.write(k)
            writeVarint(entry, ((2 shl 3) or 2).toLong())
            writeVarint(entry, v.size.toLong())
            entry.write(v)
            val entryBytes = entry.toByteArray()
            writeVarint(out, ((14 shl 3) or 2).toLong())
            writeVarint(out, entryBytes.size.toLong())
            out.write(entryBytes)
        }
        return out.toByteArray()
    }

    private fun createValidEspeakDir(modelDir: File) {
        val espeakDir = File(modelDir, "espeak-ng-data").apply { mkdirs() }
        for (name in listOf("phontab", "phonindex", "phondata", "intonations")) {
            File(espeakDir, name).writeBytes(byteArrayOf(1, 2, 3, 4))
        }
    }

    @Test
    fun prepareAndValidateForSherpaPatchesMissingOnnxMetadataAndCleansTokens() {
        val modelDir = tempFolder.newFolder("piper_model")
        val onnxFile = File(modelDir, "rem_id.onnx")
        onnxFile.writeBytes(buildMinimalOnnxModelBytes(includeSampleMeta = true))
        assertEquals(mapOf("custom_key" to "custom_val"), LocalPiperOnnxMetadataHelper.readOnnxMetadata(onnxFile))

        File(modelDir, "rem_id.onnx.json").writeText(
            """
            {
              "audio": { "sample_rate": 22500 },
              "espeak": { "voice": "id" },
              "language": { "code": "id" },
              "inference": { "noise_scale": 0.5, "length_scale": 0.95, "noise_w": 0.7 },
              "num_speakers": 1
            }
            """.trimIndent(),
            StandardCharsets.UTF_8
        )
        val tokensFile = File(modelDir, "tokens.txt")
        tokensFile.writeText("_ 0\r\n^ 1\r\n$ 2\r\n  3\r\na 14\r\n\r\n", StandardCharsets.UTF_8)
        createValidEspeakDir(modelDir)

        val inference = LocalPiperOnnxMetadataHelper.prepareAndValidateForSherpa(modelDir)
        assertEquals(0.5f, inference.noiseScale, 1e-5f)
        assertEquals(0.7f, inference.noiseScaleW, 1e-5f)
        assertEquals(0.95f, inference.lengthScale, 1e-5f)

        val patchedMeta = LocalPiperOnnxMetadataHelper.readOnnxMetadata(onnxFile)
        assertEquals("custom_val", patchedMeta["custom_key"])
        assertEquals("vits", patchedMeta["model_type"])
        assertEquals("piper", patchedMeta["comment"])
        assertEquals("Indonesian", patchedMeta["language"])
        assertEquals("id", patchedMeta["voice"])
        assertEquals("1", patchedMeta["has_espeak"])
        assertEquals("1", patchedMeta["n_speakers"])
        assertEquals("22050", patchedMeta["sample_rate"])

        val cleanedTokens = tokensFile.readText(StandardCharsets.UTF_8)
        assertFalse(cleanedTokens.contains("\r"))
        assertEquals(listOf("_ 0", "^ 1", "$ 2", "  3", "a 14"), cleanedTokens.trimEnd('\n').split('\n'))

        // Already patched: second check must be a no-op
        assertFalse(
            LocalPiperOnnxMetadataHelper.ensureSherpaPiperMetadata(
                onnxFile,
                LocalPiperOnnxMetadataHelper.resolveSidecarConfig(modelDir).metadata
            )
        )
    }

    @Test
    fun prepareAndValidateForSherpaRejectsMissingEspeakTablesBadTokensAndInvalidOnnx() {
        val missingEspeakDir = tempFolder.newFolder("missing_espeak")
        File(missingEspeakDir, "rem_id.onnx").writeBytes(buildMinimalOnnxModelBytes())
        File(missingEspeakDir, "tokens.txt").writeText("_ 0\n^ 1\n$ 2\n")
        val espeakSub = File(missingEspeakDir, "espeak-ng-data").apply { mkdirs() }
        File(espeakSub, "phontab").writeBytes(byteArrayOf(1, 2))
        var espeakFailed = false
        try {
            LocalPiperOnnxMetadataHelper.prepareAndValidateForSherpa(missingEspeakDir)
        } catch (_: IllegalStateException) {
            espeakFailed = true
        }
        assertTrue(espeakFailed)

        val badTokensDir = tempFolder.newFolder("bad_tokens")
        File(badTokensDir, "rem_id.onnx").writeBytes(buildMinimalOnnxModelBytes())
        File(badTokensDir, "tokens.txt").writeText("_ 0\n$ 2\n")
        createValidEspeakDir(badTokensDir)
        var tokenFailed = false
        try {
            LocalPiperOnnxMetadataHelper.prepareAndValidateForSherpa(badTokensDir)
        } catch (_: IllegalArgumentException) {
            tokenFailed = true
        }
        assertTrue(tokenFailed)

        val corruptOnnxDir = tempFolder.newFolder("corrupt_onnx")
        File(corruptOnnxDir, "rem_id.onnx").writeBytes(byteArrayOf(1, 2, 3, 4))
        File(corruptOnnxDir, "tokens.txt").writeText("_ 0\n^ 1\n$ 2\n")
        createValidEspeakDir(corruptOnnxDir)
        var onnxFailed = false
        try {
            LocalPiperOnnxMetadataHelper.prepareAndValidateForSherpa(corruptOnnxDir)
        } catch (_: IllegalArgumentException) {
            onnxFailed = true
        }
        assertTrue(onnxFailed)
    }

    @Test
    fun resolveLanguageCodeDetectsEnglishIndonesianAndFallback() {
        val enDir = tempFolder.newFolder("piper_en")
        File(enDir, "rem_id.onnx.json").writeText(
            """
            {
              "audio": { "sample_rate": 22050 },
              "espeak": { "voice": "en-us" },
              "language": { "code": "en_US", "name_english": "English" }
            }
            """.trimIndent(),
            StandardCharsets.UTF_8
        )
        assertEquals("en", LocalPiperOnnxMetadataHelper.resolveLanguageCode(enDir))

        val idDir = tempFolder.newFolder("piper_id")
        File(idDir, "rem_id.onnx.json").writeText(
            """
            {
              "audio": { "sample_rate": 22050 },
              "espeak": { "voice": "id" },
              "language": { "code": "id_ID" }
            }
            """.trimIndent(),
            StandardCharsets.UTF_8
        )
        assertEquals("id", LocalPiperOnnxMetadataHelper.resolveLanguageCode(idDir))

        val emptyDir = tempFolder.newFolder("piper_empty")
        assertEquals("id", LocalPiperOnnxMetadataHelper.resolveLanguageCode(emptyDir))
    }

    @Test
    fun prepareAndValidateForSherpaPatchesBilingualEnglishOnnxAndStripsDiphthongTokens() {
        val modelDir = tempFolder.newFolder("piper_bilingual")
        val idOnnx = File(modelDir, "rem_id.onnx").apply { writeBytes(buildMinimalOnnxModelBytes()) }
        val enOnnx = File(modelDir, "rem_en.onnx").apply { writeBytes(buildMinimalOnnxModelBytes()) }

        File(modelDir, "rem_id.onnx.json").writeText(
            """
            {
              "audio": { "sample_rate": 22050 },
              "espeak": { "voice": "id" },
              "language": { "code": "id" },
              "inference": { "noise_scale": 0.45, "length_scale": 1.0, "noise_w": 0.6 },
              "num_speakers": 1
            }
            """.trimIndent(),
            StandardCharsets.UTF_8
        )
        File(modelDir, "rem_en.onnx.json").writeText(
            """
            {
              "audio": { "sample_rate": 22050 },
              "espeak": { "voice": "en-us" },
              "language": { "code": "en_US", "name_english": "English" },
              "inference": { "noise_scale": 0.667, "length_scale": 1.05, "noise_w": 0.8 },
              "num_speakers": 1
            }
            """.trimIndent(),
            StandardCharsets.UTF_8
        )

        File(modelDir, "tokens.txt").writeText("_ 0\n^ 1\n$ 2\n  3\na 4\n", StandardCharsets.UTF_8)
        val enTokens = File(modelDir, "tokens_en.txt").apply {
            writeText(
                "\uFEFF_ 0\r\n^ 1\r\n$ 2\r\n  3\na 9\r\nɪ 10\r\naɪ 4\r\naʊ 5\r\nɔɪ 6\r\neɪ 7\r\noʊ 8\r\n",
                StandardCharsets.UTF_8
            )
        }
        createValidEspeakDir(modelDir)

        val idDefaults = LocalPiperOnnxMetadataHelper.prepareAndValidateForSherpa(modelDir)
        assertEquals(0.45f, idDefaults.noiseScale, 1e-5f)

        val enDefaults = LocalPiperOnnxMetadataHelper.resolveInferenceDefaults(modelDir, "en")
        assertEquals(0.667f, enDefaults.noiseScale, 1e-5f)
        assertEquals(0.8f, enDefaults.noiseScaleW, 1e-5f)
        assertEquals(1.05f, enDefaults.lengthScale, 1e-5f)

        val idMeta = LocalPiperOnnxMetadataHelper.readOnnxMetadata(idOnnx)
        assertEquals("Indonesian", idMeta["language"])
        assertEquals("id", idMeta["voice"])

        val enMeta = LocalPiperOnnxMetadataHelper.readOnnxMetadata(enOnnx)
        assertEquals("vits", enMeta["model_type"])
        assertEquals("piper", enMeta["comment"])
        assertEquals("English", enMeta["language"])
        assertEquals("en-us", enMeta["voice"])
        assertEquals("1", enMeta["has_espeak"])
        assertEquals("1", enMeta["add_blank"])
        assertEquals("22050", enMeta["sample_rate"])

        val cleanedEnTokens = enTokens.readText(StandardCharsets.UTF_8)
        assertFalse(cleanedEnTokens.contains("\r"))
        assertFalse(cleanedEnTokens.contains("\uFEFF"))
        assertTrue(cleanedEnTokens.contains("a 9"))
        assertTrue(cleanedEnTokens.contains("ɪ 10"))
        assertFalse(cleanedEnTokens.contains("aɪ 4"))
        assertFalse(cleanedEnTokens.contains("oʊ 8"))
    }

    @Test
    fun validateAndSanitizeTokensFileDropsDiphthongsOnlyWhenPermittedAndRejectsOverlongTokens() {
        val dir = tempFolder.newFolder("tokens_len")
        val strictFile = File(dir, "tokens.txt").apply {
            writeText("_ 0\n^ 1\n$ 2\naɪ 3\n", StandardCharsets.UTF_8)
        }
        var strictFailed = false
        try {
            LocalPiperOnnxMetadataHelper.validateAndSanitizeTokensFile(strictFile, dropMultiCodePointTokens = false)
        } catch (_: IllegalArgumentException) {
            strictFailed = true
        }
        assertTrue(strictFailed)

        val droppableFile = File(dir, "tokens_droppable.txt").apply {
            writeText("\uFEFF_ 0\n^ 1\n$ 2\na 3\naɪ 4\n", StandardCharsets.UTF_8)
        }
        LocalPiperOnnxMetadataHelper.validateAndSanitizeTokensFile(droppableFile, dropMultiCodePointTokens = true)
        assertEquals("_ 0\n^ 1\n$ 2\na 3\n", droppableFile.readText(StandardCharsets.UTF_8))

        val tooLongEnFile = File(dir, "tokens_en.txt").apply {
            writeText("_ 0\n^ 1\n$ 2\ninvalid 3\n", StandardCharsets.UTF_8)
        }
        var longEnFailed = false
        try {
            LocalPiperOnnxMetadataHelper.validateAndSanitizeTokensFile(tooLongEnFile, dropMultiCodePointTokens = true)
        } catch (_: IllegalArgumentException) {
            longEnFailed = true
        }
        assertTrue(longEnFailed)
    }
}

