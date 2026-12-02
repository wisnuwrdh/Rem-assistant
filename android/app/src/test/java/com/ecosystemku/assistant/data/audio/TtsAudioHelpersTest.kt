package com.ecosystemku.assistant.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TtsAudioHelpersTest {

    @Test
    fun ttsEngineModeFromKeyParsesAllModesAndFallsBackToAuto() {
        assertEquals(TtsEngineMode.AUTO, TtsEngineMode.fromKey("auto"))
        assertEquals(TtsEngineMode.SUPERTONIC_LOCAL, TtsEngineMode.fromKey("SUPERTONIC"))
        assertEquals(TtsEngineMode.ANDROID_LOCAL, TtsEngineMode.fromKey(" android_tts "))
        assertEquals(TtsEngineMode.FISH_AUDIO, TtsEngineMode.fromKey("fish_audio"))
        assertEquals(TtsEngineMode.ELEVENLABS, TtsEngineMode.fromKey("elevenlabs"))
        assertEquals(TtsEngineMode.CLIPS_ONLY, TtsEngineMode.fromKey("clips_only"))
        assertEquals(TtsEngineMode.AUTO, TtsEngineMode.fromKey(null))
        assertEquals(TtsEngineMode.AUTO, TtsEngineMode.fromKey("unknown_engine"))
    }

    @Test
    fun indonesianNormalizerFormatsRupiahTimePercentAndMarkdown() {
        val raw = "**Pengeluaran** `makan`: Rp 25.000 pada 14:30 -> budget tersisa 75%."
        val normalized = IndonesianTtsNormalizer.normalize(raw)
        assertEquals(
            "Pengeluaran makan: dua puluh lima ribu rupiah pada jam empat belas lewat tiga puluh ke budget tersisa tujuh puluh lima persen.",
            normalized
        )
    }

    @Test
    fun indonesianNormalizerHandlesOClockPukulMillionRupiahDatesAndOrdinals() {
        assertEquals("pukul sembilan", IndonesianTtsNormalizer.normalize("pukul 09:00"))
        assertEquals("satu juta lima ratus ribu rupiah", IndonesianTtsNormalizer.normalize("Rp 1.500.000"))
        assertEquals("dua koma lima juta rupiah", IndonesianTtsNormalizer.normalize("Rp 2,5 jt"))
        assertEquals("seribu rupiah", IndonesianTtsNormalizer.normalize("Rp 1.000"))
        assertEquals(
            "dua desember dua ribu dua puluh enam, tahap kedua selama lima belas menit.",
            IndonesianTtsNormalizer.normalize("2026-12-02, tahap ke-2 selama 15 menit.")
        )
        assertEquals(
            "yang dengan untuk tautan",
            IndonesianTtsNormalizer.normalize("yg dgn utk https://example.com/a/b")
        )
    }

    @Test
    fun mapArchiveEntryTargetNormalizesNestedOnnxAndVoiceStylesAndIgnoresMetadata() {
        assertEquals(
            "duration_predictor.onnx",
            SupertonicModelManager.mapArchiveEntryTarget("duration_predictor.onnx")
        )
        assertEquals(
            "vocoder.onnx",
            SupertonicModelManager.mapArchiveEntryTarget("supertonic-2/onnx/vocoder.onnx")
        )
        assertEquals(
            "unicode_indexer.json",
            SupertonicModelManager.mapArchiveEntryTarget("onnx/unicode_indexer.json")
        )
        assertEquals(
            "voice_styles/F1.json",
            SupertonicModelManager.mapArchiveEntryTarget("supertonic/voice_styles/F1.json")
        )
        assertEquals(
            "voice_styles/M2.json",
            SupertonicModelManager.mapArchiveEntryTarget("M2.json")
        )

        assertNull(SupertonicModelManager.mapArchiveEntryTarget("__MACOSX/onnx/._vocoder.onnx"))
        assertNull(SupertonicModelManager.mapArchiveEntryTarget("supertonic/.DS_Store"))
        assertNull(SupertonicModelManager.mapArchiveEntryTarget("supertonic/README.md"))
        assertNull(SupertonicModelManager.mapArchiveEntryTarget(""))
    }

    @Test
    fun supertonicTuningConfigClampedEnforcesSafeBounds() {
        val raw = SupertonicTuningConfig(
            steps = 99,
            speed = 0.1f,
            pitch = 2.5f,
            blendVoice = "  F3  ",
            blendRatio = 1.2f
        )
        val clamped = raw.clamped()
        assertEquals(SupertonicTuningConfig.MAX_STEPS, clamped.steps)
        assertEquals(SupertonicTuningConfig.MIN_SPEED, clamped.speed, 0.0001f)
        assertEquals(SupertonicTuningConfig.MAX_PITCH, clamped.pitch, 0.0001f)
        assertEquals("F3", clamped.blendVoice)
        assertEquals(SupertonicTuningConfig.MAX_BLEND_RATIO, clamped.blendRatio, 0.0001f)

        val noBlend = SupertonicTuningConfig(blendVoice = " ", blendRatio = 0.5f).clamped()
        assertNull(noBlend.blendVoice)
        assertEquals(0f, noBlend.blendRatio, 0.0001f)
    }

    @Test
    fun blendStyleTensorsBlendsSafelyAndPreservesRowNormWhenRequested() {
        val a = floatArrayOf(1f, 0f, 0f, 1f)
        val b = floatArrayOf(0f, 1f, 1f, 0f)

        val same = SupertonicTtsEngine.blendStyleTensors(a, b, ratio = 0f, rowDim = 2)
        assertEquals(1f, same[0], 0.0001f)
        assertEquals(0f, same[1], 0.0001f)

        val blended = SupertonicTtsEngine.blendStyleTensors(a, b, ratio = 0.5f, rowDim = 2)
        val expected = kotlin.math.sqrt(0.5f)
        assertEquals(expected, blended[0], 0.001f)
        assertEquals(expected, blended[1], 0.001f)
        assertEquals(expected, blended[2], 0.001f)
        assertEquals(expected, blended[3], 0.001f)

        val mismatch = SupertonicTtsEngine.blendStyleTensors(a, floatArrayOf(1f, 2f), ratio = 0.5f, rowDim = 2)
        assertEquals(1f, mismatch[0], 0.0001f)
        assertEquals(0f, mismatch[1], 0.0001f)
    }

    @Test
    fun normalizeWavSamplesBoostsQuietAudioWithoutClipping() {
        val quiet = floatArrayOf(0f, 0.1f, -0.2f, 0.05f)
        val boosted = SupertonicTtsEngine.normalizeWavSamples(quiet, targetPeak = 0.88f, maxGain = 4.0f)
        // Peak was 0.2 -> target 0.88 needs 4.4x gain, capped at maxGain 4.0x -> -0.80
        assertEquals(0.4f, boosted[1], 0.001f)
        assertEquals(-0.8f, boosted[2], 0.001f)

        val loud = floatArrayOf(0.5f, -1.2f, 0.9f)
        val limited = SupertonicTtsEngine.normalizeWavSamples(loud, targetPeak = 0.88f, maxGain = 4.0f)
        for (s in limited) {
            org.junit.Assert.assertTrue(kotlin.math.abs(s) <= 0.98f)
        }
    }

    @Test
    fun callRoutingUsesMediaForSpeakerAndA2dpAndCommunicationOnlyForEarpiece() {
        org.junit.Assert.assertFalse(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.SPEAKER, hasA2dp = false))
        org.junit.Assert.assertFalse(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.BLUETOOTH, hasA2dp = true))
        org.junit.Assert.assertFalse(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.WIRED_HEADSET, hasA2dp = false))
        org.junit.Assert.assertTrue(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.EARPIECE, hasA2dp = false))
        org.junit.Assert.assertTrue(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.BLUETOOTH, hasA2dp = false))
    }

    @Test
    fun encodeWav16BitMonoBytesWritesValidRiffHeaderAndPcmPayload() {
        val wav = SupertonicTtsEngine.encodeWav16BitMonoBytes(
            samples = floatArrayOf(0.1f, 0.5f, -0.5f),
            sampleRate = 44100
        )
        assertEquals('R'.code.toByte(), wav[0])
        assertEquals('I'.code.toByte(), wav[1])
        assertEquals('F'.code.toByte(), wav[2])
        assertEquals('F'.code.toByte(), wav[3])
        assertEquals('W'.code.toByte(), wav[8])
        assertEquals('A'.code.toByte(), wav[9])
        assertEquals('V'.code.toByte(), wav[10])
        assertEquals('E'.code.toByte(), wav[11])
        assertEquals(44 + 6, wav.size)
    }

    @Test
    fun postProcessWavSamplesTrimsExcessSilenceNormalizesRmsAndFadesEdges() {
        val sampleRate = 1000 // 40ms padding = 40 samples, 4ms fade = 4 samples
        val leadingSilence = FloatArray(150) { 0f }
        val active = FloatArray(40) { idx -> if (idx % 2 == 0) 0.05f else -0.05f }
        val trailingSilence = FloatArray(150) { 0f }
        val input = leadingSilence + active + trailingSilence

        val processed = SupertonicTtsEngine.postProcessWavSamples(input, sampleRate = sampleRate)
        // Trimmed to at most 40 + 40 + 40 = 120 samples (much shorter than 340)
        org.junit.Assert.assertTrue(processed.size in 40..125)
        // Edges fade to zero without exceeding 0.92f ceiling
        assertEquals(0f, processed.first(), 0.0001f)
        assertEquals(0f, processed.last(), 0.0001f)
        org.junit.Assert.assertTrue(processed.all { kotlin.math.abs(it) <= 0.92f })
    }

    @Test
    fun elevenLabsUrlAndPayloadRespectModelCapabilities() {
        assertEquals(
            "https://api.elevenlabs.io/v1/text-to-speech/voice123/stream?output_format=mp3_44100_128",
            TtsAudioManager.buildElevenLabsStreamUrl("", "voice123")
        )
        assertEquals(
            "https://api.elevenlabs.io/v1/text-to-speech/voice123/stream?output_format=mp3_44100_128",
            TtsAudioManager.buildElevenLabsStreamUrl("https://api.elevenlabs.io/", "voice123")
        )
        assertEquals(
            "https://api.elevenlabs.io/v1/text-to-speech/voice123/stream?output_format=mp3_44100_128",
            TtsAudioManager.buildElevenLabsStreamUrl("https://api.elevenlabs.io/v1/text-to-speech/", "voice123")
        )

        val flashJson = TtsAudioManager.buildElevenLabsRequestJson("Halo Tuan", "eleven_flash_v2_5")
        org.junit.Assert.assertTrue(flashJson.contains("\"model_id\":\"eleven_flash_v2_5\""))
        org.junit.Assert.assertTrue(flashJson.contains("\"language_code\":\"id\""))

        val multiJson = TtsAudioManager.buildElevenLabsRequestJson("Halo Tuan", "eleven_multilingual_v2")
        org.junit.Assert.assertTrue(multiJson.contains("\"model_id\":\"eleven_multilingual_v2\""))
        org.junit.Assert.assertFalse(multiJson.contains("language_code"))

        assertEquals(
            "ElevenLabs HTTP 402: Free users cannot use library voices via the API.",
            TtsAudioManager.parseElevenLabsErrorMessage(
                402,
                """{"detail":{"status":"payment_required","message":"Free users cannot use library voices via the API."}}"""
            )
        )
    }
}
