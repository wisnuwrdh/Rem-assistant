# ElevenLabs Indonesian TTS Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add ElevenLabs TTS provider configuration, Indonesian-only prompt/streaming routing (no `[JA]` tags), and RAM-backed MP3 playback for both regular chat and Call Mode.

**Architecture:** Extend `AiConfigField`/`ApiKeyStore` with 4 ElevenLabs fields, add `TtsEngineMode.ELEVENLABS`, route `RemChatOrchestrator` streaming through `CallSentenceSplitter` without `JA_RULE` when ElevenLabs is active, fetch ElevenLabs MP3 bytes in `TtsAudioManager` into `InMemoryWavRegistry` (with `.mp3`/`.wav` path hints), and add a Setelan configuration card + test button.

**Tech Stack:** Kotlin 2.0.21, Jetpack Compose, OkHttp, Media3 ExoPlayer 1.4.1, Android Keystore AES-256-GCM, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-02-elevenlabs-tts-design.md`

## Global Constraints

- Do NOT send `JA_RULE` / `[JA]...[/JA]` instructions to the LLM when ElevenLabs is the active TTS engine.
- Send `"language_code": "id"` only for ElevenLabs Flash/Turbo v2.5 models (`eleven_flash_*`, `eleven_turbo_v2_5`); omit `language_code` for `eleven_multilingual_v2` to avoid HTTP 422 errors.
- Keep Fish Audio `[JA]` flow and Supertonic/Android TTS local flows intact.
- Keep `README.md` and `android/README.md` synced.

## Review Focus

- `TtsEngineMode.AUTO` when user configured ElevenLabs AND still has an old Fish Audio key (or vice versa) — ElevenLabs must take precedence when `isElevenLabsConfigured()` is true, without triggering `[JA]` generation.
- `ELEVENLABS_BASE_URL` entered with or without `/v1` or trailing `/` — URL builder must produce valid `.../v1/text-to-speech/<voiceId>/stream?...`.
- `eleven_multilingual_v2` vs `eleven_flash_v2_5` request JSON — must omit `language_code` for `eleven_multilingual_v2`.
- Call Mode network drop or invalid ElevenLabs key — must not leave `_isCallAudioBusy` stuck `true` and must fall back cleanly to local TTS.

---

### Task 1: Add ElevenLabs Config Fields & `TtsEngineMode.ELEVENLABS`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/ApiKeyStore.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsEngineMode.kt:1-40`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt`

- [ ] **Step 1: Add unit test for `TtsEngineMode.ELEVENLABS` and URL/payload helper**
- [ ] **Step 2: Add `ELEVENLABS_API_KEY`, `ELEVENLABS_VOICE_ID`, `ELEVENLABS_MODEL`, `ELEVENLABS_BASE_URL` to `AiConfigField`, `AiConfigSnapshot`, and `ApiKeyStore.isElevenLabsConfigured()`**
- [ ] **Step 3: Add `TtsEngineMode.ELEVENLABS` to `TtsEngineMode.kt` and update `TtsEngineMode.AUTO` description**

---

### Task 2: Support ElevenLabs MP3 Playback in `InMemoryWavDataSource` & `TtsAudioManager`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/InMemoryWavDataSource.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt`

- [ ] **Step 1: Extend `InMemoryWavRegistry.register` with `ext: String = "wav"` path segment (`memwav://<key>/audio.<ext>`)**
- [ ] **Step 2: Add `TtsAudioManager` helpers (`buildElevenLabsStreamUrl`, `buildElevenLabsRequestJson`, `fetchElevenLabsAudioBytes`, `tryPlayElevenLabs`, `playElevenLabsTestSample`)**
- [ ] **Step 3: Wire ElevenLabs into `playTts`, `startSpeechStream` (both chat and Call Mode, with local fallback on failure), `enterCallMode` (skip Supertonic prewarm when ElevenLabs active), `prewarmPreferredEngineAsync`, and `getCallEngineLabel()` (`"ElevenLabs · Cloud"`)**

---

### Task 3: Route Indonesian Streaming Without `[JA]` in `RemChatOrchestrator`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt:175-195`

- [ ] **Step 1: Update `RemChatOrchestrator.streamReply` so `usesElevenLabs` disables `includeJapaneseTts` (`JA_RULE`), disables unnecessary Supertonic prewarm, and enables `CallSentenceSplitter` streaming in both Chat and Call Mode**

---

### Task 4: Add ElevenLabs Setup Card & Test Button in `SetelanScreen`, `AsistenViewModel`, `MainActivity`, & Sync Docs

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`
- Modify: `README.md`
- Modify: `android/README.md`

- [ ] **Step 1: Add `isTestingElevenLabs` state and `testElevenLabsVoice()` to `AsistenViewModel.kt`**
- [ ] **Step 2: Add "ElevenLabs Cloud (Indonesia · Chat & Call)" config section + Test Suara button in `SetelanScreen.kt` and wire in `MainActivity.kt`**
- [ ] **Step 3: Update `README.md` and `android/README.md`**
