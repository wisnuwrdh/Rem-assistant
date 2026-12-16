package com.ecosystemku.assistant.data.audio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class TtsAudioHelpersTest {

    @Test
    fun ttsEngineModeFromKeyParsesCloudModesAndMapsLegacyLocalModesToAuto() {
        assertEquals(TtsEngineMode.AUTO, TtsEngineMode.fromKey("auto"))
        assertEquals(TtsEngineMode.AUTO, TtsEngineMode.fromKey("SUPERTONIC"))
        assertEquals(TtsEngineMode.AUTO, TtsEngineMode.fromKey(" android_tts "))
        assertEquals(TtsEngineMode.FISH_AUDIO, TtsEngineMode.fromKey("fish_audio"))
        assertEquals(TtsEngineMode.ELEVENLABS, TtsEngineMode.fromKey("elevenlabs"))
        assertEquals(TtsEngineMode.LOCAL_PIPER, TtsEngineMode.fromKey("local_piper"))
        assertEquals(TtsEngineMode.LOCAL_PIPER, TtsEngineMode.fromKey(" LOCAL_PIPER "))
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
    fun languageGatedNormalizationOnlyExpandsIndonesian() {
        assertEquals(
            "Harga: dua puluh lima ribu rupiah pada jam empat belas lewat tiga puluh",
            IndonesianTtsNormalizer.normalizeForLanguage("**Harga**: Rp 25.000 pada 14:30", "id")
        )
        assertEquals(
            "Price: $10 at 14:30",
            IndonesianTtsNormalizer.normalizeForLanguage("**Price**: $10 at 14:30", "en")
        )
        assertEquals(
            "14:30に東京へ行く",
            IndonesianTtsNormalizer.normalizeForLanguage("14:30に東京へ行く", "ja")
        )
        assertEquals(
            "Meet at 14:30 with Rp 5000",
            IndonesianTtsNormalizer.normalizeForLanguage("**Meet** at 14:30 with `Rp 5000`", "auto")
        )
    }

    @Test
    fun callRoutingUsesMediaForSpeakerAndA2dpAndCommunicationOnlyForEarpiece() {
        assertFalse(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.SPEAKER, hasA2dp = false))
        assertFalse(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.BLUETOOTH, hasA2dp = true))
        assertFalse(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.WIRED_HEADSET, hasA2dp = false))
        assertTrue(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.EARPIECE, hasA2dp = false))
        assertTrue(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.BLUETOOTH, hasA2dp = false))
    }

    @Test
    fun elevenLabsProviderBuildsUrlLanguagePayloadAndErrorMessages() {
        assertEquals(
            "https://api.elevenlabs.io/v1/text-to-speech/voice123/stream?output_format=mp3_44100_128",
            ElevenLabsTtsProvider.buildStreamUrl("", "voice123")
        )
        assertEquals(
            "https://api.elevenlabs.io/v1/text-to-speech/voice123/stream?output_format=mp3_44100_128",
            ElevenLabsTtsProvider.buildStreamUrl("https://api.elevenlabs.io/", "voice123")
        )
        assertEquals(
            "https://api.elevenlabs.io/v1/text-to-speech/voice123/stream?output_format=mp3_44100_128",
            ElevenLabsTtsProvider.buildStreamUrl("https://api.elevenlabs.io/v1/text-to-speech/", "voice123")
        )

        val flashIdJson = ElevenLabsTtsProvider.buildRequestJson("Halo Tuan", "eleven_flash_v2_5", "id")
        assertTrue(flashIdJson.contains("\"model_id\":\"eleven_flash_v2_5\""))
        assertTrue(flashIdJson.contains("\"language_code\":\"id\""))

        val flashEnJson = ElevenLabsTtsProvider.buildRequestJson("Hello Master", "eleven_flash_v2_5", "en")
        assertTrue(flashEnJson.contains("\"language_code\":\"en\""))

        val flashAutoJson = ElevenLabsTtsProvider.buildRequestJson("Mixed text", "eleven_flash_v2_5", "auto")
        assertFalse(flashAutoJson.contains("language_code"))

        val multiJson = ElevenLabsTtsProvider.buildRequestJson("Halo Tuan", "eleven_multilingual_v2", "id")
        assertTrue(multiJson.contains("\"model_id\":\"eleven_multilingual_v2\""))
        assertFalse(multiJson.contains("language_code"))

        assertEquals(
            "ElevenLabs HTTP 402: Free users cannot use library voices via the API.",
            ElevenLabsTtsProvider.parseErrorMessage(
                402,
                """{"detail":{"status":"payment_required","message":"Free users cannot use library voices via the API."}}"""
            )
        )
    }

    @Test
    fun fishAudioProviderPayloadErrorAndConfigValidation() {
        assertTrue(
            FishAudioTtsProvider.isConfigured(
                TtsProviderConfig(apiKey = "fish_key", baseUrl = "https://api.fish.audio/v1/tts")
            )
        )
        assertFalse(
            FishAudioTtsProvider.isConfigured(
                TtsProviderConfig(apiKey = "", baseUrl = "https://api.fish.audio/v1/tts")
            )
        )
        assertFalse(
            FishAudioTtsProvider.isConfigured(
                TtsProviderConfig(apiKey = "fish_key", baseUrl = "ftp://invalid")
            )
        )

        val reqJson = FishAudioTtsProvider.buildRequestJson("こんにちは", "")
        assertTrue(reqJson.contains("\"reference_id\":\"eb79df9571014449b42bcd869f86fe0a\""))
        assertTrue(reqJson.contains("\"format\":\"mp3\""))
        assertFalse(reqJson.contains("\"language"))

        assertEquals(
            "Fish Audio HTTP 401: Invalid token",
            FishAudioTtsProvider.parseErrorMessage(401, """{"message":"Invalid token"}""")
        )
    }

    @Test
    fun providerRegistryResolvesOrderedCandidatesForAutoAndSpecificModes() {
        val configs = mapOf(
            TtsProviderId.ELEVENLABS to TtsProviderConfig(apiKey = "el_key", voiceId = "v1"),
            TtsProviderId.FISH_AUDIO to TtsProviderConfig(apiKey = "fa_key")
        )

        val autoList = TtsProviderRegistry.resolveCandidates(TtsEngineMode.AUTO) { configs.getValue(it) }
        assertEquals(listOf(TtsProviderId.ELEVENLABS, TtsProviderId.FISH_AUDIO), autoList.map { it.first.id })

        val elOnly = TtsProviderRegistry.resolveCandidates(TtsEngineMode.ELEVENLABS) { configs.getValue(it) }
        assertEquals(listOf(TtsProviderId.ELEVENLABS), elOnly.map { it.first.id })

        val fishOnly = TtsProviderRegistry.resolveCandidates(TtsEngineMode.FISH_AUDIO) { configs.getValue(it) }
        assertEquals(listOf(TtsProviderId.FISH_AUDIO), fishOnly.map { it.first.id })

        val piperOnly = TtsProviderRegistry.resolveCandidates(TtsEngineMode.LOCAL_PIPER) { configs.getValue(it) }
        assertTrue(piperOnly.isEmpty())

        val clipsOnly = TtsProviderRegistry.resolveCandidates(TtsEngineMode.CLIPS_ONLY) { configs.getValue(it) }
        assertTrue(clipsOnly.isEmpty())
    }

    @Test
    fun callAudioBusyStaysTrueWhileTargetLanguageTtsIsFetching() {
        assertTrue(
            TtsAudioManager.computeCallAudioBusy(
                isStreamFeeding = false,
                isFetching = true,
                isExoActive = false
            )
        )
        assertFalse(
            TtsAudioManager.computeCallAudioBusy(
                isStreamFeeding = false,
                isFetching = false,
                isExoActive = false
            )
        )
    }

    @Test
    fun ttsErrorBannerAndWarningClassifierFlagsHttpAndEmptyAudioErrors() {
        assertTrue(TtsHttpHelpers.isCloudTtsErrorBanner("ElevenLabs HTTP 401: Invalid API key"))
        assertTrue(TtsHttpHelpers.isCloudTtsErrorBanner("Fish Audio mengembalikan audio kosong."))
        assertFalse(TtsHttpHelpers.isCloudTtsErrorBanner("ElevenLabs aktif (Indonesia (id))"))

        assertEquals(
            "Gagal suara TTS: ElevenLabs HTTP 401: Invalid key",
            TtsAudioManager.formatErrorBanner("ElevenLabs HTTP 401: Invalid key")
        )
        assertEquals(
            "Gagal memutar suara",
            TtsAudioManager.formatErrorBanner("Gagal memutar suara")
        )
    }

    @Test
    fun hasSpeakableContentRejectsPunctuationOnlyStrings() {
        assertFalse(TtsAudioManager.hasSpeakableContent("\"."))
        assertFalse(TtsAudioManager.hasSpeakableContent("...!? "))
        assertTrue(TtsAudioManager.hasSpeakableContent("Halo!"))
        assertTrue(TtsAudioManager.hasSpeakableContent("こんにちは"))
    }

    @Test
    fun transientStreamResetErrorsAreDetectedAndFormattedClearly() {
        assertTrue(TtsHttpHelpers.isTransientStreamError(java.io.IOException("stream was reset: INTERNAL_ERROR")))
        assertTrue(TtsHttpHelpers.isTransientStreamError(java.io.EOFException("unexpected end of stream")))
        assertFalse(TtsHttpHelpers.isTransientStreamError(IllegalStateException("ElevenLabs HTTP 401: Unauthorized")))
        assertTrue(TtsHttpHelpers.isCloudTtsErrorBanner("stream was reset: INTERNAL_ERROR"))

        val formatted = TtsAudioManager.formatErrorBanner("stream was reset: INTERNAL_ERROR")
        assertTrue(formatted.startsWith("Gagal suara TTS:"))
        assertTrue(formatted.contains("terputus", ignoreCase = true))
    }

    @Test
    fun hiddenStageSuppressesNormalChatAudioButAllowsCallModeTts() {
        assertTrue(TtsAudioManager.shouldSuppressChatAudio(isMuted = false, isChatSuppressed = true, inCall = false))
        assertFalse(TtsAudioManager.shouldSuppressChatAudio(isMuted = false, isChatSuppressed = true, inCall = true))
        assertTrue(TtsAudioManager.shouldSuppressChatAudio(isMuted = true, isChatSuppressed = false, inCall = false))
        assertTrue(TtsAudioManager.shouldSuppressChatAudio(isMuted = true, isChatSuppressed = true, inCall = true))
    }

    @Test
    fun localPiperPrimaryAndPrewarmRulesRespectModeCloudAndInstallStatus() {
        assertTrue(
            TtsAudioManager.shouldUseLocalPiperPrimary(
                mode = TtsEngineMode.LOCAL_PIPER,
                hasCloudCandidates = true,
                isLocalInstalled = true
            )
        )
        assertFalse(
            TtsAudioManager.shouldUseLocalPiperPrimary(
                mode = TtsEngineMode.LOCAL_PIPER,
                hasCloudCandidates = true,
                isLocalInstalled = false
            )
        )
        assertTrue(
            TtsAudioManager.shouldUseLocalPiperPrimary(
                mode = TtsEngineMode.AUTO,
                hasCloudCandidates = false,
                isLocalInstalled = true
            )
        )
        assertFalse(
            TtsAudioManager.shouldUseLocalPiperPrimary(
                mode = TtsEngineMode.AUTO,
                hasCloudCandidates = true,
                isLocalInstalled = true
            )
        )
        assertFalse(
            TtsAudioManager.shouldUseLocalPiperPrimary(
                mode = TtsEngineMode.ELEVENLABS,
                hasCloudCandidates = false,
                isLocalInstalled = true
            )
        )

        assertTrue(TtsAudioManager.shouldPrewarmLocalPiper(TtsEngineMode.LOCAL_PIPER, isLocalInstalled = true))
        assertTrue(TtsAudioManager.shouldPrewarmLocalPiper(TtsEngineMode.AUTO, isLocalInstalled = true))
        assertFalse(TtsAudioManager.shouldPrewarmLocalPiper(TtsEngineMode.AUTO, isLocalInstalled = false))
        assertFalse(TtsAudioManager.shouldPrewarmLocalPiper(TtsEngineMode.ELEVENLABS, isLocalInstalled = true))
        assertFalse(TtsAudioManager.shouldPrewarmLocalPiper(TtsEngineMode.CLIPS_ONLY, isLocalInstalled = true))
    }

    @Test
    fun callAudioBusyStaysTrueWhileLocalAudioTrackIsPlaying() {
        assertTrue(
            TtsAudioManager.computeCallAudioBusy(
                isStreamFeeding = false,
                isFetching = false,
                isExoActive = false,
                isLocalTrackActive = true
            )
        )
    }

    @Test
    fun cloudTtsPipelinePrefetchesWithBoundedConcurrencyAndPreservesFifoOrder() = runBlocking {
        val active = AtomicInteger(0)
        val maxObserved = AtomicInteger(0)
        val enqueuedTexts = mutableListOf<String>()
        val inputs = listOf("satu", "dua", "tiga", "empat")

        val res = CloudTtsPipeline.execute(
            maxConcurrency = 2,
            ioDispatcher = Dispatchers.Default,
            isAborted = { false },
            produceRequests = { emit ->
                inputs.forEach { emit(CloudTtsChunkRequest(it, "id")) }
            },
            synthesize = { req ->
                val cur = active.incrementAndGet()
                maxObserved.updateAndGet { prev -> maxOf(prev, cur) }
                try {
                    // Chunk pertama sengaja lebih lambat dari chunk kedua untuk menguji urutan FIFO
                    when (req.text) {
                        "satu" -> delay(60L)
                        "dua" -> delay(10L)
                        else -> delay(20L)
                    }
                    Result.success(req.text)
                } finally {
                    active.decrementAndGet()
                }
            },
            onChunkReady = { chunkIndex, _, payload ->
                assertEquals(enqueuedTexts.size, chunkIndex)
                enqueuedTexts.add(payload)
                true
            }
        )

        assertTrue(res.anyQueued)
        assertFalse(res.abortedOnInitialFailure)
        assertEquals(inputs, enqueuedTexts)
        assertTrue("Expected concurrent prefetch (maxObserved=${maxObserved.get()})", maxObserved.get() in 2..2)
    }

    @Test
    fun cloudTtsPipelineAbortsOnInitialFailureAndContinuesOnLaterChunkFailure() = runBlocking {
        val initialFailRes = CloudTtsPipeline.execute(
            maxConcurrency = 2,
            ioDispatcher = Dispatchers.Default,
            isAborted = { false },
            produceRequests = { emit ->
                emit(CloudTtsChunkRequest("awal", "id"))
                emit(CloudTtsChunkRequest("kedua", "id"))
            },
            synthesize = { req ->
                if (req.text == "awal") {
                    Result.failure(IllegalStateException("offline"))
                } else {
                    delay(80L)
                    Result.success(req.text)
                }
            },
            onChunkReady = { _, _, _ -> true }
        )

        assertFalse(initialFailRes.anyQueued)
        assertTrue(initialFailRes.abortedOnInitialFailure)
        assertEquals("offline", initialFailRes.lastError?.message)

        val enqueuedAfterFirst = mutableListOf<String>()
        val midFailRes = CloudTtsPipeline.execute(
            maxConcurrency = 2,
            ioDispatcher = Dispatchers.Default,
            isAborted = { false },
            produceRequests = { emit ->
                emit(CloudTtsChunkRequest("c0", "id"))
                emit(CloudTtsChunkRequest("c1", "id"))
                emit(CloudTtsChunkRequest("c2", "id"))
            },
            synthesize = { req ->
                if (req.text == "c1") Result.failure(IllegalStateException("chunk1_err"))
                else Result.success(req.text)
            },
            onChunkReady = { _, _, payload ->
                enqueuedAfterFirst.add(payload)
                true
            }
        )

        assertTrue(midFailRes.anyQueued)
        assertFalse(midFailRes.abortedOnInitialFailure)
        assertEquals(listOf("c0", "c2"), enqueuedAfterFirst)
    }

    @Test
    fun foreignPronunciationDictionaryAppliesOnlyWhenEnabledForLocalPiper() {
        val raw = "Besok kita ada meeting jam 09:00 bahas update budget di Google dengan AI."
        // Default (Cloud TTS): preserves English words like "budget" and "meeting"
        assertEquals(
            "Besok kita ada meeting jam sembilan bahas update budget di Google dengan AI.",
            IndonesianTtsNormalizer.normalize(raw)
        )
        // Local Piper Indonesian: respells single foreign words/acronyms for Indonesian espeak
        val local = IndonesianTtsNormalizer.normalize(raw, applyForeignPronunciation = true)
        assertTrue(local.contains("miting"))
        assertTrue(local.contains("apdet"))
        assertTrue(local.contains("bajet"))
        assertTrue(local.contains("gugel"))
        assertTrue(local.contains("e ai"))

        // English segments skip Indonesian normalizer and loanword respelling completely
        assertEquals(
            "Let's check the budget at 09:00 on Google.",
            IndonesianTtsNormalizer.normalizeForLanguage(
                "**Let's** check the budget at 09:00 on Google.",
                "en",
                applyForeignPronunciation = true
            )
        )
    }

    @Test
    fun prepareLocalPiperChunksPreservesExplicitTtsSegEnAndDetectsUntaggedEnglishSentencesAndQuotes() {
        val tagged = "Untuk meminta garam, bilang \"[TTS_SEG:en]Could you pass the salt, please?[/TTS_SEG]\" ya Tuan."
        val taggedChunks = TtsAudioManager.prepareLocalPiperChunks(tagged, hasEnglishModel = true)
        assertEquals(3, taggedChunks.size)
        assertEquals("id", taggedChunks[0].languageCode)
        assertEquals("en", taggedChunks[1].languageCode)
        assertEquals("Could you pass the salt, please?", taggedChunks[1].text)
        assertEquals("id", taggedChunks[2].languageCode)

        val untaggedQuote = "Untuk menolak halus, Tuan bisa bilang \"I appreciate the offer, but I have to pass.\" di rapat."
        val quoteChunks = TtsAudioManager.prepareLocalPiperChunks(untaggedQuote, hasEnglishModel = true)
        assertEquals(3, quoteChunks.size)
        assertEquals("id", quoteChunks[0].languageCode)
        assertEquals("en", quoteChunks[1].languageCode)
        assertEquals("I appreciate the offer, but I have to pass.", quoteChunks[1].text)
        assertEquals("id", quoteChunks[2].languageCode)

        val untaggedSentence = "Good morning! How are you feeling today? Hari ini jadwal meeting jam 10:00."
        val sentChunks = TtsAudioManager.prepareLocalPiperChunks(untaggedSentence, hasEnglishModel = true)
        assertEquals(2, sentChunks.size)
        assertEquals("en", sentChunks[0].languageCode)
        assertTrue(sentChunks[0].text.contains("Good morning!"))
        assertTrue(sentChunks[0].text.contains("How are you feeling today?"))
        assertEquals("id", sentChunks[1].languageCode)
        assertTrue(sentChunks[1].text.contains("miting"))
        assertTrue(sentChunks[1].text.contains("jam sepuluh"))

        // When English model is NOT installed, all chunks route to Indonesian model
        // while explicit [TTS_SEG:en] still skips Indonesian number expansion.
        val idOnlyChunks = TtsAudioManager.prepareLocalPiperChunks(
            "Harga: Rp 10.000. [TTS_SEG:en]It costs 10 dollars.[/TTS_SEG]",
            hasEnglishModel = false
        )
        assertTrue(idOnlyChunks.all { it.languageCode == "id" })
        assertTrue(idOnlyChunks.any { it.text.contains("sepuluh ribu rupiah") })
        assertTrue(idOnlyChunks.any { it.text.contains("It costs 10 dollars.") })
    }
}

