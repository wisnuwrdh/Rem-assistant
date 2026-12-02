# Local TTS Optimization & Call Audio Fix Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Eliminate the ~5s first-audio delay in local TTS chat, fix silent audio in Call Mode, and apply all 5 local TTS optimizations (ONNX inference/memory, zero-disk RAM playback, chunking/TTFA, full Indonesian *terbilang* + RMS loudness, and Android `TextToSpeech` fallback tuning).

**Architecture:** All changes remain inside the Android app's audio, orchestrator, parser, and test layers (`data/audio/`, `data/network/`, `domain/asisten/`, `ui/asisten/`, and `src/test/`). `SupertonicTtsEngine` switches from per-step Java 3D array allocations + disk `.wav` writes to reusable direct tensor buffers + in-memory WAV bytes streamed via a Media3 `DataSource`. `CallAudioRouter` + `TtsAudioManager` align turn-based Call Mode to `USAGE_MEDIA` with active audio focus for Speaker/Bluetooth/Wired headsets while reserving `MODE_IN_COMMUNICATION` only for Earpiece, and `IndonesianTtsNormalizer` + `SseTagParser.splitForTts` handle full Indonesian *terbilang* and punctuation-safe chunking.

**Tech Stack:** Kotlin 2.0.21, ONNX Runtime Android 1.21.1, Media3 ExoPlayer 1.4.1, Android `TextToSpeech`, JUnit 4.

## Global Constraints

- Minimum SDK 26, compile/target SDK 35, Java/Kotlin target 17 (`android/app/build.gradle.kts`).
- Keep `TtsAudioManager` lip-sync (`TeeAudioProcessor` `rmsSink` at ~30 Hz for ExoPlayer, ~18 Hz pulse for Android TTS) and `PlaybackParameters` pitch shifting functional.
- Keep `SupertonicModelManager` ZIP/Folder/Style import and `EcosystemBackupRepository` compatibility intact.
- Maintain `README.md` sync for any modified interfaces, flags, or test suites.

## Review Focus

- Call Mode with Bluetooth TWS connected while `SpeechRecognizer` starts and cancels between turns — must play Rem's reply audibly over TWS without SCO/focus deadlock.
- Call Mode with `isTtsMuted = true` or `TtsEngineMode.ANDROID_LOCAL` (no Supertonic model imported) — must either speak audibly via prewarmed Android TTS or surface clear muted state without silent failure.
- Long assistant replies (> 1,400 chars) and responses containing decimals/versions/URLs (`v1.3.0`, `3.14`, `https://...`) — must not truncate mid-reply or split mid-number.
- Cold start / post-180s idle unload followed by an immediate message — `prewarm` and synthesis must not contend on `walkTopDown()` or re-optimize ONNX graphs unnecessarily.
- Very quiet or short single-word Supertonic chunks (`"Baik."`) followed by normal sentences — must not jump 4x in volume or click at chunk boundaries.

---

### Task 1: Fix Silent Call Mode Audio Routing, Audio Focus, & `_isSpeaking` Flicker

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/CallAudioRouter.kt:123-311`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt:226-385, 423-478, 853-916`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt:3622-3651`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt`

**Interfaces:**
- Produces: `CallAudioRouter.requiresCommunicationUsage` (`false` for `SPEAKER`, `BLUETOOTH` A2DP/media-capable, and `WIRED_HEADSET`; `true` only for `EARPIECE` or explicit SCO-only fallback) and `TtsAudioManager.prewarmCallEnginesAsync()`.

- [ ] **Step 1: Write unit test for call audio stream/usage selection helper**

Add a pure helper `TtsAudioManager.shouldUseCommunicationStream(route: CallAudioRoute, hasA2dp: Boolean): Boolean` (returns `useCommunicationUsage`) and test in `TtsAudioHelpersTest.kt`:

```kotlin
@Test
fun callRoutingUsesMediaForSpeakerAndA2dpAndCommunicationOnlyForEarpiece() {
    assertFalse(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.SPEAKER, hasA2dp = false))
    assertFalse(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.BLUETOOTH, hasA2dp = true))
    assertFalse(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.WIRED_HEADSET, hasA2dp = false))
    assertTrue(TtsAudioManager.shouldUseCommunicationStream(CallAudioRoute.EARPIECE, hasA2dp = false))
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.TtsAudioHelpersTest"` (from `android/`)
Expected: FAIL (`Unresolved reference: shouldUseCommunicationStream`).

- [ ] **Step 3: Fix `CallAudioRouter` so turn-based Call Mode uses `MODE_NORMAL` + `USAGE_MEDIA` for Speaker, Bluetooth A2DP, and Wired Headset**

In `CallAudioRouter.kt` (`applyRouteApi31` & `applyRouteLegacy`):
- Because `RemCallScreen` turns off the mic (`SpeechRecognizer.cancel()`) while Rem speaks, route `BLUETOOTH` (when `TYPE_BLUETOOTH_A2DP` or `TYPE_BLE_HEADSET` is present) and `WIRED_HEADSET` through `MODE_NORMAL` + `clearCommunicationDevice()` + `_requiresCommunicationUsage.value = false`, keeping `MODE_IN_COMMUNICATION` + `setCommunicationDevice` only for `EARPIECE` (or SCO-only devices lacking A2DP).
- Ensure `routeToSpeaker()` also leaves `audioManager.mode = MODE_NORMAL` cleanly even if an external device is connected and the user manually toggles to Speaker.

- [ ] **Step 4: Fix `TtsAudioManager` audio focus, Android TTS prewarm in Call Mode, and `_isSpeaking` flicker**

In `TtsAudioManager.kt`:
- In `applyPlayerAudioUsage(inCall: Boolean)`: pass `handleAudioFocus = true` (change `!inCall` to `true`) on `exoPlayer.setAudioAttributes(..., true)` so ExoPlayer reclaims transient audio focus after `SpeechRecognizer` finishes mic capture.
- In `enterCallMode`: if `engineMode == TtsEngineMode.ANDROID_LOCAL` or `!supertonicEngine.isModelAvailable()`, launch `ensureAndroidTtsReady()` in `scope.launch` so Android TTS is ready before the first spoken reply.
- In `speakAndroidChunk`: only set `KEY_PARAM_STREAM = AudioManager.STREAM_VOICE_CALL` when `callAudioRouter.requiresCommunicationUsage.value` is `true`; otherwise use `AudioManager.STREAM_MUSIC`.
- In `Player.Listener.onPlaybackStateChanged`: when `playbackState == Player.STATE_ENDED` while `isCallStreamFeeding` is `true`, do not immediately flash `_isSpeaking.value = false` until `finally` of `callStreamJob` confirms no more chunks remain (`refreshCallAudioBusy()`).

- [ ] **Step 5: Run unit tests to verify**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.TtsAudioHelpersTest"`
Expected: PASS.

---

### Task 2: Eliminate `walkTopDown()` Per-Chunk I/O & Disk `.wav` Roundtrips

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/InMemoryWavDataSource.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/SupertonicModelManager.kt:22-72`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/SupertonicTtsEngine.kt:89-165, 553-583`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt:203-225, 409-441, 704-753`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt`

**Interfaces:**
- Produces:
  - `SupertonicModelManager.isInstalledFast(): Boolean`
  - `SupertonicModelManager.getSelectedVoiceFast(): String`
  - `SupertonicTtsEngine.synthesizeChunkToWavBytes(...): ByteArray?`
  - `InMemoryWavDataSourceFactory` registering RAM WAV payloads by URI key (`memwav://<id>`) and releasing them once closed/removed.

- [ ] **Step 1: Write unit test for WAV byte encoding & fast voice/install checks**

Add tests in `TtsAudioHelpersTest.kt`:

```kotlin
@Test
fun encodeWav16BitMonoBytesWritesValidRiffHeaderAndPcmPayload() {
    val wav = SupertonicTtsEngine.encodeWav16BitMonoBytes(floatArrayOf(0f, 0.5f, -0.5f), sampleRate = 44100)
    assertEquals('R'.code.toByte(), wav[0])
    assertEquals('I'.code.toByte(), wav[1])
    assertEquals('F'.code.toByte(), wav[2])
    assertEquals('F'.code.toByte(), wav[3])
    assertEquals(44 + 6, wav.size)
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.TtsAudioHelpersTest"`
Expected: FAIL (`Unresolved reference: encodeWav16BitMonoBytes`).

- [ ] **Step 3: Add `isInstalledFast()` / `getSelectedVoiceFast()` to `SupertonicModelManager`**

In `SupertonicModelManager.kt`:
- Cache `cachedInstalled: Boolean?` (invalidated on `import*` and `deleteModel`) and check `REQUIRED_CORE_FILES.all { File(modelRootDir, it).let { f -> f.isFile && f.length() > 0L } }` + `File(modelRootDir, VOICE_STYLES_DIR).list()?.any { it.endsWith(".json", ignoreCase = true) } == true` without `walkTopDown()`.
- `getSelectedVoiceFast()` reads `PREF_SELECTED_VOICE` directly from `prefs` (falling back to `"F1"` or first voice file) without calling `getStatus()`.
- Update `SupertonicTtsEngine.isModelAvailable()` to call `modelManager.isInstalledFast()`.

- [ ] **Step 4: Implement `InMemoryWavDataSource` & `synthesizeChunkToWavBytes`**

- Create `InMemoryWavDataSource.kt` extending Media3 `BaseDataSource(false)` backed by a `ConcurrentHashMap<String, ByteArray>` registry (`register(id, bytes)` -> returns `Uri.parse("memwav://$id")`, `evict(id)` on player release/stop/completion).
- Extract `SupertonicTtsEngine.encodeWav16BitMonoBytes(samples: FloatArray, sampleRate: Int): ByteArray` (used by `synthesizeChunkToWavBytes`, while keeping `synthesizeChunkToWavFile` delegating if needed).
- Wire `DefaultMediaSourceFactory(InMemoryWavDataSourceFactory)` or custom `MediaSource` in `TtsAudioManager`'s `ExoPlayer` for `memwav://` URIs (falling back to `DefaultDataSource.Factory` for `file://` assets and Fish Audio `.mp3`s).
- In `TtsAudioManager.startSpeechStream` and `tryPlaySupertonic`, skip `PlaybackParameters(1.0f, pitch)` when `abs(tuning.pitch - 1.0f) < 0.005f` by passing `PlaybackParameters.DEFAULT`.

- [ ] **Step 5: Run unit tests to verify**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.TtsAudioHelpersTest"`
Expected: PASS.

---

### Task 3: Optimize ONNX Runtime Inference, Direct Tensor Buffers, & Cold Load

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/SupertonicTtsEngine.kt:103-483`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt:409-422`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt:454-565`

**Interfaces:**
- Consumes: `SupertonicModelManager.getSelectedVoiceFast()`, `SupertonicModelManager.isInstalledFast()`
- Produces: Zero-nested-array `runInferenceLocked`, `.ort_cache` optimized model reuse, streaming JSON parsing for `unicode_indexer.json` & `voice_styles/*.json`, and earlier prewarm on `AsistenViewModel` init/tab activation when Supertonic is enabled & installed.

- [ ] **Step 1: Optimize `runInferenceLocked` tensor reuse & direct `FloatBuffer` reads**

In `SupertonicTtsEngine.kt`:
- Create `latentMaskTensor` once before `for (step in 0 until totalSteps)` and reuse `textMaskTensor` inside the loop (removing `stepTextMaskTensor` creation).
- Pre-allocate reusable direct `ByteBuffer`s (`xtBuffer` / `xtArray`) for `noisy_latent` and read `(vectorEstResult.get(0) as OnnxTensor).floatBuffer` directly into `xt` without calling `.value` (`Array<Array<FloatArray>>`).
- Similarly read `dpResult` and `vocoderResult` via `(result.get(0) as OnnxTensor).floatBuffer` instead of `.value`.

- [ ] **Step 2: Optimize `ensureLoadedLocked`, `SessionOptions`, & streaming JSON parsing**

In `SupertonicTtsEngine.kt`:
- In `OrtSession.SessionOptions()`:
  - Keep `setIntraOpNumThreads(INTRA_OP_THREADS)`, `setInterOpNumThreads(1)`, `setOptimizationLevel(OptLevel.ALL_OPT)`.
  - Add `addConfigEntry("session.intra_op.allow_spinning", "0")`.
  - Add `setOptimizedModelFilePath(File(ortCacheDir, "${modelName}.ort").absolutePath)` under `filesDir/tts_models/supertonic3/.ort_cache/` (clearing `.ort_cache` in `SupertonicModelManager` whenever a model ZIP/folder is imported or deleted).
  - Optionally enable XNNPACK inside `runCatching { addXnnpack(mapOf("intra_op_num_threads" to INTRA_OP_THREADS.toString())) }` if available in ORT 1.21.1 without breaking fallback.
- Replace `Json.parseToJsonElement` in `loadIndexer` and `parseStyleFile` with `android.util.JsonReader` streaming reads so `unicode_indexer.json` and `voice_styles/*.json` do not allocate full `JsonArray` ASTs.

- [ ] **Step 3: Prewarm Supertonic earlier & use low-latency steps in Call Mode**

- In `AsistenViewModel`: trigger `audioManager.prewarmSupertonicAsync()` when `AsistenScreen` is active in foreground and `ttsEngineMode` is `AUTO` (without Fish key) or `SUPERTONIC_LOCAL` and model is installed, so the model is already warm before the user sends a message.
- In `TtsAudioManager.startSpeechStream`: when `inCall == true`, cap effective steps to `minOf(tuning.steps, 5)` (unless user explicitly wants higher, or add a clear fast-call cap) so diffusion inference in Call Mode runs ~40% faster.

- [ ] **Step 4: Run existing unit tests to verify no regressions**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.TtsAudioHelpersTest"`
Expected: PASS.

---

### Task 4: Fix `SseTagParser.splitForTts` Truncation/Decimal Bugs & Lower First-Chunk Threshold

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt:1586-1620`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt:400-405, 701, 762`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt:187-189`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/network/SseTagParserTest.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/CallSentenceSplitterTest.kt`

**Interfaces:**
- Produces: `SseTagParser.splitForTts(text: String, minLen: Int = 12, maxChunks: Int = 16, maxTotalChars: Int = 4000, maxChunkChars: Int = 240): List<String>`

- [ ] **Step 1: Write failing tests for decimal/abbreviation splitting, >500/>1400 char non-truncation, and `maxChunkChars` splitting**

In `SseTagParserTest.kt`:

```kotlin
@Test
fun splitForTtsPreservesLongTextDecimalsAndCapsChunkLength() {
    val text = "Versi 1.3.0 rilis hari ini, dr. Budi cek saldo Rp. 25.000 di Jl. Sudirman. " +
        "Kalimat kedua sangat panjang ".repeat(12) + "Selesai."
    val chunks = SseTagParser.splitForTts(
        text = text,
        minLen = 40,
        maxChunks = 16,
        maxTotalChars = 4000,
        maxChunkChars = 220
    )
    assertTrue(chunks.size >= 2)
    assertFalse(chunks.first().endsWith("1."))
    assertFalse(chunks.first().endsWith("dr."))
    assertTrue(chunks.all { it.length <= 240 })
    assertTrue(chunks.last().endsWith("Selesai."))
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.SseTagParserTest"`
Expected: FAIL (no parameter `maxChunkChars` / splits on `"1."` and `"dr."`).

- [ ] **Step 3: Update `SseTagParser.splitForTts`, `TtsAudioManager`, & `RemChatOrchestrator`**

- In `SseTagParser.splitForTts`:
  - Raise default `maxTotalChars` to `4000`, `maxChunks` to `16`, and add `maxChunkChars: Int = 240`.
  - Split sentences only at sentence-ending punctuation (`。`, `！`, `？`, `!`, `?`, or `.` followed by whitespace/end-of-string and NOT preceded by common abbreviations `rp`, `no`, `dr`, `jl`, `mr`, `mrs`, `ms`, `prof`, `dll`, `dsb`, `dst`, `hal`, `tgl` or digits like `1.3`).
  - If a single sentence exceeds `maxChunkChars`, break on clause delimiters (`,`, `;`, `:`, or whitespace) rather than letting a giant chunk stall ONNX synthesis.
- In `TtsAudioManager`: pass `maxTotalChars = 4000, maxChunks = 16` in `startSpeechStream`, `tryPlaySupertonic`, and `tryPlayAndroidTts` (fixing the silent 500-char cutoff in Android TTS).
- In `RemChatOrchestrator` line 188: pass `CallSentenceSplitter(minFirstChunkChars = 22, minFollowupChunkChars = 110)` so the first sentence starts synthesizing immediately without breaking `CallSentenceSplitter`'s default-arg test in `CallSentenceSplitterTest.kt`.

- [ ] **Step 4: Run tests to verify**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.SseTagParserTest" --tests "com.ecosystemku.assistant.domain.asisten.CallSentenceSplitterTest"`
Expected: PASS.

---

### Task 5: Full Indonesian *Terbilang* Normalization & Smooth RMS Audio Post-Processing

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsEngineMode.kt:79-176`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/SupertonicTtsEngine.kt:484-552, 640-665`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt`

**Interfaces:**
- Produces:
  - `IndonesianTtsNormalizer.numberToWordsId(value: Long): String`
  - `SupertonicTtsEngine.postProcessWavSamples(samples: FloatArray, sampleRate: Int, targetRms: Float = 0.16f, maxGain: Float = 3.5f): FloatArray`

- [ ] **Step 1: Write unit tests for full Indonesian *terbilang*, URLs/abbreviations, and RMS + trim/fade audio post-processing**

Update `TtsAudioHelpersTest.kt` (updating assertions for `Rp 25.000`, `14:30`, `75%`, `pukul 09:00`, `Rp 1.500.000`, `Rp 2,5 jt`, `Rp 1.000` to full spoken words, plus adding cases for standalone numbers, dates, ordinals `ke-2`, URLs, and silence trimming + RMS normalization).

- [ ] **Step 2: Run test to verify it fails**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.TtsAudioHelpersTest"`
Expected: FAIL.

- [ ] **Step 3: Implement full *terbilang* & precompiled regexes in `IndonesianTtsNormalizer` + `SupertonicTtsEngine`**

- In `IndonesianTtsNormalizer`:
  - Precompile all `Regex` objects in the `object` (`NEWLINE_REGEX`, `MULTI_SPACE_REGEX`, `URL_REGEX`, `ISO_DATE_REGEX`, `ORDINAL_REGEX`, `DECIMAL_REGEX`, `INTEGER_REGEX`, `ABBREV_REGEX`).
  - Implement `numberToWordsId(value: Long): String` (handling 0..999_999_999_999 including `seratus`, `seribu`, `sebelas`, `-belas`, `-puluh`, `-ratus`, `-ribu`, `-juta`, `-miliar`).
  - Normalize URLs (`https://...` → `"tautan"`), ISO dates (`2026-12-02` → `"dua desember dua ribu dua puluh enam"`), `Rp/IDR`, `HH:mm`, `%`, ordinals (`ke-2` → `"kedua"`), decimals, standalone numbers, and common abbreviations (`yg`, `dgn`, `utk`, `dll`, `dsb`, `s/d`).
- In `SupertonicTtsEngine`:
  - Precompile regexes in `companion object` (`EMOJI_EXTRA_STRIP`, `SPECIAL_SYMBOLS_REGEX`, `SPACE_REGEX`), and extend `removeEmojis` to strip `\u200D`, `\uFE0F`, `0x2300..0x23FF`, `0x2B00..0x2BFF`.
  - Add `postProcessWavSamples`: trim leading/trailing digital silence (`abs(s) < 0.004f`, keeping up to 40 ms tail), normalize by RMS (`targetRms = 0.16f`, `maxGain = 3.5f`) with soft peak ceiling at `0.92f`, and apply 4 ms linear fade-in/fade-out at boundaries (keeping `normalizeWavSamples` as a tested helper or delegating cleanly).

- [ ] **Step 4: Run unit tests to verify**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.TtsAudioHelpersTest"`
Expected: PASS.

---

### Task 6: Android `TextToSpeech` Prewarm & Quality Tuning + `README.md` Sync

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt:514-519, 853-916`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt:454-565, 1292-1296`
- Modify: `README.md:112-125, 259, 306, 316`

- [ ] **Step 1: Prewarm Android `TextToSpeech` & select best offline `id-ID` voice**

In `TtsAudioManager.kt`:
- Add `fun prewarmPreferredEngineAsync()` that prewarms Supertonic when `engineMode != ANDROID_LOCAL && supertonicEngine.isModelAvailable()`, or prewarms `ensureAndroidTtsReady()` when `engineMode == ANDROID_LOCAL || !supertonicEngine.isModelAvailable()`.
- Inside `ensureAndroidTtsReady()`, after language setup succeeds, pick the highest-quality offline Indonesian `Voice` from `instance.voices` (`locale.language in setOf("id", "in")` and `!isNetworkConnectionRequired`, preferring `QUALITY_VERY_HIGH` / `QUALITY_HIGH`), and apply a natural default speech rate (`1.02f`) / pitch (`1.0f`).
- Call `prewarmPreferredEngineAsync()` in `AsistenViewModel` on init (`refreshAsistenPrefsIntoState`) and when `setTtsEngineMode` changes.

- [ ] **Step 2: Update `README.md` & run full unit test suite**

- Document the in-memory WAV playback, `.ort_cache` + direct tensor buffers, `terbilang` normalization, `SseTagParser.splitForTts` improvements, and updated Call Mode audio routing in `README.md`.
- Run full unit tests from `android/`: `gradle :app:testDebugUnitTest --no-daemon`
- Expected: All tests PASS.
