# Supertonic 3 TTS Optimization & Call Audio Fix Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Eliminate TTS latency/dropouts, fix quiet Call Mode speaker volume, and add in-app Supertonic 3 voice testing, preset blending, and tuning controls (`steps`, `speed`, `pitch`, custom `.json` style import) for Rem Assistant.

**Architecture:** Expose tuning and 2-voice latent blending directly inside `SupertonicTtsEngine` + `SupertonicModelManager`, add safe peak normalization in WAV export, switch half-duplex Call Mode speaker routing to `MODE_NORMAL` + `USAGE_MEDIA`, unify streaming sentence TTS for both Call Mode and normal Chat Mode with early ONNX prewarm and synchronous channel lifecycle, and surface Test Suara + sliders in `SetelanScreen`.

**Tech Stack:** Kotlin, Jetpack Compose, Media3 ExoPlayer (`PlaybackParameters`), ONNX Runtime Android (`1.21.1`), JUnit4.

## Global Constraints

- Android minSdk 26, compileSdk/targetSdk 35, Kotlin + Jetpack Compose + Material 3.
- Preserve existing `IndonesianTtsNormalizer`, `TtsEngineMode`, and `CallSentenceSplitter` contracts tested in `TtsAudioHelpersTest` and `CallSentenceSplitterTest`.
- Do not break TWS/Bluetooth (`A2DP`, `BLE_HEADSET`, `BLUETOOTH_SCO`) or wired headset routing in `CallAudioRouter`.
- Keep Fish Audio `[JA]...[/JA]` cloud TTS flow intact when `FISH_AUDIO` or `AUTO` with `TTS_API_KEY` is active.

## Review Focus

- Empty or symbol-only LLM chunks after normalization must never crash WAV writing or silence subsequent sentences.
- Blending two voice styles with mismatched tensor dimensions must safely fall back to the primary style without throwing.
- Importing a single `.json` voice style must validate `style_ttl` and `style_dp` fields and reject invalid JSON without wiping existing models.
- Call Mode speaker route must still force speaker when external BT/headset is connected and user explicitly taps Speaker toggle, while using full-volume `USAGE_MEDIA` when no external audio device is connected.
- Streaming TTS in normal Chat Mode must cancel cleanly if LLM triggers a search/action retry round or user taps Stop.

---

### Task 1: Supertonic Tuning, 2-Voice Blending, & WAV Peak Normalization

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsEngineMode.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/SupertonicModelManager.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/SupertonicTtsEngine.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt`

**Interfaces:**
- Produces: `SupertonicTuningConfig`, updated `SupertonicModelStatus(tuning: SupertonicTuningConfig)`, `SupertonicModelManager.setTuning(SupertonicTuningConfig)`, `SupertonicModelManager.importSingleVoiceStyle(Uri, String?)`, `SupertonicTtsEngine.blendStyleTensors(...)`, `SupertonicTtsEngine.normalizeWavSamples(...)`.

- [ ] **Step 1: Add unit tests for tensor blending and WAV peak normalization in `TtsAudioHelpersTest.kt`**
  - Test `SupertonicTtsEngine.blendStyleTensors` (ratio 0 returns primary, ratio 0.5 blends linearly and preserves row L2 norm when `rowDim > 0`, mismatched sizes fall back to primary).
  - Test `SupertonicTtsEngine.normalizeWavSamples` (quiet samples scaled toward `0.88f` within `maxGain = 4.0f`, silent array unchanged, loud samples never clip above `0.98f`).
  - Test `SupertonicTuningConfig.clamped()` bounds (`steps in 2..12`, `speed in 0.7f..1.4f`, `pitch in 0.85f..1.2f`, `blendRatio in 0f..0.8f`).

- [ ] **Step 2: Add `SupertonicTuningConfig` to `TtsEngineMode.kt` and update `SupertonicModelStatus`**

- [ ] **Step 3: Update `SupertonicModelManager.kt` for tuning prefs & single `.json` style import**
  - Persist `steps`, `speed`, `pitch`, `blendVoice`, `blendRatio` in `supertonic_prefs`.
  - Add `importSingleVoiceStyle(uri: Uri, displayName: String?)` validating JSON contains `style_ttl` and `style_dp`.

- [ ] **Step 4: Update `SupertonicTtsEngine.kt` for blending, defaults (`steps = 8`, `speed = 0.96f`), thread count (`2..4`), and `normalizeWavSamples`**

---

### Task 2: Fix Call Mode Volume, Streaming Race Condition, & Pitch Control

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/CallAudioRouter.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt`

**Interfaces:**
- Consumes: `SupertonicTuningConfig`, `SupertonicModelManager.importSingleVoiceStyle`.
- Produces: `TtsAudioManager.prewarmSupertonicAsync()`, `TtsAudioManager.startSpeechStream(inCall: Boolean)`, `TtsAudioManager.enqueueSpeechSentence(sentence: String)`, `TtsAudioManager.finishSpeechStream(tailText: String?, fallbackClip: String? = null)`, `TtsAudioManager.playSupertonicTestSample()`, `TtsAudioManager.setSupertonicTuning(...)`, `TtsAudioManager.importSupertonicStyleFile(...)`.

- [ ] **Step 1: Update `CallAudioRouter.routeToSpeaker()`**
  - When `!hasExternalOutputDevice()`, route speaker with `MODE_NORMAL` and `_requiresCommunicationUsage.value = false` (`USAGE_MEDIA`) for full speaker loudness.
  - When external BT/wired device IS connected and user forces speaker (`forceSpeaker == true`), use `MODE_IN_COMMUNICATION` + `setCommunicationDevice(speaker)` / `isSpeakerphoneOn = true` + `_requiresCommunicationUsage.value = true`.

- [ ] **Step 2: Update `SseTagParser.splitForTts` to accept `maxTotalChars: Int = 500`**
  - Preserve `500` default for Fish Audio while allowing `1400` for local Supertonic.

- [ ] **Step 3: Refactor `TtsAudioManager.kt`**
  - Fix `startSpeechStream` / `enqueueSpeechSentence` / `finishSpeechStream` so `Channel` creation, send, and close happen synchronously without coroutine-ordering races.
  - Apply `exoPlayer.setPlaybackParameters(PlaybackParameters(1.0f, pitch))` for Supertonic playback and reset to `(1.0f, 1.0f)` for clips/Fish Audio.
  - Lower Supertonic sub-chunk `minLen` to `50` and raise `maxChunks` to `12` (`maxTotalChars = 1400`).
  - Add `prewarmSupertonicAsync()`, `playSupertonicTestSample()`, `setSupertonicTuning()`, and `importSupertonicStyleFile()`.

---

### Task 3: Chat-Mode Streaming TTS & Early Prewarm

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/CallSentenceSplitter.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/CallSentenceSplitterTest.kt`

**Interfaces:**
- Consumes: `TtsAudioManager.prewarmSupertonicAsync()`, `startSpeechStream`, `enqueueSpeechSentence`, `finishSpeechStream`.

- [ ] **Step 1: Update `CallSentenceSplitter` default thresholds (`minFirstChunkChars = 45, minFollowupChunkChars = 140`)**
  - Add test in `CallSentenceSplitterTest.kt` verifying first sentence >= 45 chars emits immediately while short follow-ups batch cleanly.

- [ ] **Step 2: Update `RemChatOrchestrator.kt`**
  - Call `audioManager.prewarmSupertonicAsync()` at start of `streamReply` when local Supertonic is eligible.
  - Use `CallSentenceSplitter(minFirstChunkChars = 45, minFollowupChunkChars = 140)` for both Call Mode AND normal Chat Mode when `!snap0.isMuted && !usesFishAudio && snap0.ttsEngineMode != TtsEngineMode.CLIPS_ONLY`.
  - Keep `resetSpeechStreamForRetry()` on search/action retry rounds and fallback to `playTts` / `fallbackClip` if streaming didn't start.

---

### Task 4: Wire Tuning, Blend, Single Style Import, & Test Suara to UI

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`

**Interfaces:**
- Consumes: `AsistenViewModel.testSupertonicVoice()`, `setSupertonicTuning(SupertonicTuningConfig)`, `importSupertonicStyleFile(Uri, String?)`.

- [ ] **Step 1: Add ViewModel methods & UI wiring in `AsistenViewModel.kt` and `MainActivity.kt`**
- [ ] **Step 2: Add "Test Suara", "Import Style (.json)", Blend 2 Preset controls, and Speed / Pitch / Steps sliders in `SetelanScreen.kt`**
- [ ] **Step 3: Review all modified files for syntax, imports, and edge cases**
