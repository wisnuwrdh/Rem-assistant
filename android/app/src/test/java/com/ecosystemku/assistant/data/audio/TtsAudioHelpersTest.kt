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
        assertEquals(TtsEngineMode.CLIPS_ONLY, TtsEngineMode.fromKey("clips_only"))
        assertEquals(TtsEngineMode.AUTO, TtsEngineMode.fromKey(null))
        assertEquals(TtsEngineMode.AUTO, TtsEngineMode.fromKey("unknown_engine"))
    }

    @Test
    fun indonesianNormalizerFormatsRupiahTimePercentAndMarkdown() {
        val raw = "**Pengeluaran** `makan`: Rp 25.000 pada 14:30 -> budget tersisa 75%."
        val normalized = IndonesianTtsNormalizer.normalize(raw)
        assertEquals(
            "Pengeluaran makan: 25 ribu rupiah pada jam 14 lewat 30 ke budget tersisa 75 persen.",
            normalized
        )
    }

    @Test
    fun indonesianNormalizerHandlesOClockPukulAndMillionRupiah() {
        assertEquals("pukul 9", IndonesianTtsNormalizer.normalize("pukul 09:00"))
        assertEquals("1 juta 500 ribu rupiah", IndonesianTtsNormalizer.normalize("Rp 1.500.000"))
        assertEquals("2 koma 5 juta rupiah", IndonesianTtsNormalizer.normalize("Rp 2,5 jt"))
        assertEquals("seribu rupiah", IndonesianTtsNormalizer.normalize("Rp 1.000"))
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
}
