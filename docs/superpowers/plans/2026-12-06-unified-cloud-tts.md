# Unified Cloud TTS & Bilingual Tutor Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace Supertonic 3 ONNX and Android `TextToSpeech` with a modular Cloud TTS provider architecture (ElevenLabs and Fish Audio), a unified per-provider Settings UI with language selection, and bilingual segment-level TTS routing so Rem keeps chat text in Indonesian while speaking target languages or acting as a bilingual language tutor.

**Architecture:** Introduce a `TtsProvider` + `TtsProviderRegistry` layer in `data/audio/` paired with per-provider encrypted/plain storage in `ApiKeyStore`. Extend `SseTagParser`, `ChatSseClient`, `RemPromptBuilder`, and `RemChatOrchestrator` to support `[TTS:<lang>]...[/TTS]` (plus legacy `[JA]`) for full-response target-language speech and `[TTS_SEG:<lang>]...[/TTS_SEG]` for inline bilingual tutor segments streamed through `InMemoryWavRegistry` and `ExoPlayer` (`TeeAudioProcessor` lip-sync + `CallAudioRouter`). Remove all Supertonic/Android TTS classes, ONNX Gradle dependencies, Call Mode WebView memory-swap code, and Supertonic backup artifacts while keeping Rem's 43 bundled `.mp3` clips intact as reactions and fallback.

**Tech Stack:** Kotlin 2.0.21, Jetpack Compose + Material 3, Media3 ExoPlayer (`TeeAudioProcessor`), OkHttp + OkHttp SSE, kotlinx.serialization, Android Keystore AES-256-GCM, JUnit 4 (`junit:junit:4.13.2`).

**Spec:** `docs/superpowers/specs/2026-12-06-unified-cloud-tts-design.md`

## Global Constraints

- Minimum Android SDK 26, compile/target SDK 35, Java 17 (`android/app/build.gradle.kts`).
- Unit tests run on pure JVM JUnit 4 (`testImplementation(libs.junit)`) without Robolectric or Android framework mocks; keep logic under test pure Kotlin or interface-abstracted.
- Preserve all 43 bundled character `.mp3` clips in `assets/live2d/characters/rem/audio/`, `playBundledAssetClip`, `playAssetViaMediaPlayer`, `InMemoryWavRegistry`, `CallAudioRouter`, `TeeAudioProcessor` RMS lip-sync, and separate `isTtsMuted` vs. `isClipMuted`.
- Secret TTS API keys must stay encrypted via AES-256-GCM in `ApiKeyStore` and must never be exported in ZIP or Google Drive backups.
- Never feed non-Indonesian segments through `IndonesianTtsNormalizer`.
- Update `README.md` and `android/README.md` to match the final architecture.

## Review Focus

- **Unclosed `[TTS_SEG:<lang>]` during live SSE streaming:** Partial tags like `"[TTS_SEG:en]Hello"` at chunk boundaries must not leak `[TTS_SEG:...` into the visible chat bubble and must not cause `CallSentenceSplitter` to emit a partial/broken tag. (Pinned by tests in Task 3.)
- **Legacy preference & key migration (`"supertonic"`, `"android_tts"`, `enc_elevenlabs_*`, `enc_tts_*`, `enc_fish_audio`):** Existing user settings must seamlessly resolve to `TtsEngineMode.AUTO` and read previously saved ElevenLabs/Fish Audio credentials without re-entry. (Pinned by tests in Task 1 & Task 2.)
- **Per-provider credential/language isolation:** Updating Fish Audio API key, Voice ID, Model, Base URL, or Language must never overwrite ElevenLabs values and vice versa. (Pinned by tests in Task 2.)
- **Language-gated text normalization:** Numbers, times, and currencies inside `en`/`ja`/`auto` segments (`"14:30"`, `"Rp 5000"` in English quote) must not expand to Indonesian words, while `id` segments still expand `"Rp 25.000"` -> `"dua puluh lima ribu rupiah"`. (Pinned by tests in Task 1.)
- **Cloud TTS error reporting & mute/clip isolation:** HTTP errors (401/402/429), invalid Base URLs, and empty bodies produce `"<Provider> HTTP <code>: <reason>"` messages without crashing, and Chat Mode still triggers bundled fallback clips only when `!isClipMuted`. (Pinned by tests in Task 1 & verified in Task 4.)

---

## File Structure

- **Create:**
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsProvider.kt` — `TtsProvider` interface, `TtsProviderSpec`, `TtsProviderConfig`, `TtsSynthesisRequest`, `TtsAudioPayload`, shared HTTP error-body JSON extraction helper.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/ElevenLabsTtsProvider.kt` — ElevenLabs streaming MP3 client, URL builder, `language_code` forwarding, and error parser.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/FishAudioTtsProvider.kt` — Fish Audio `/v1/tts` MP3 client and error parser.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsProviderRegistry.kt` — Registered provider lookup and priority resolution for `TtsEngineMode`.
  - `android/app/src/test/java/com/ecosystemku/assistant/data/local/ApiKeyStoreTtsTest.kt` — Pure JVM tests for per-provider storage isolation and legacy key migration.
- **Delete:**
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/SupertonicModelManager.kt`
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/SupertonicTtsEngine.kt`
- **Modify:**
  - `android/gradle/libs.versions.toml` & `android/app/build.gradle.kts` — Remove `onnxruntime-android`.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsEngineMode.kt` — Clean modes (`AUTO`, `ELEVENLABS`, `FISH_AUDIO`, `CLIPS_ONLY`), `TtsProviderId`, `SpeechSegment`, `TtsLanguagePreset`, and `normalizeForTtsLanguage()`.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/local/ApiKeyStore.kt` — Add `TtsFieldKind`, `TtsProviderSnapshot`, `TtsPrefsStorage`, per-provider encrypted/plain storage + legacy fallback.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt` & `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/CallSentenceSplitter.kt` — `[TTS:<lang>]`, `[JA]`, and `[TTS_SEG:<lang>]` stripping/extraction + segment-safe streaming.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/network/ChatSseClient.kt` & `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt` — Language-aligned prompt rules and `Done` TTS payload extraction.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt` & `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt` — Unified Cloud TTS playback, bilingual segment queue, translation fallback, and error callback.
  - `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`, `AsistenScreen.kt`, `SetelanScreen.kt`, `MainActivity.kt` — Unified Cloud TTS Settings card, ViewModel state/test actions, and removal of Supertonic UI + Call Mode WebView destroy/recreate.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/backup/EcosystemBackupRepository.kt` — Remove Supertonic backup/restore DTOs, files, and style unpacking.
  - `android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt`, `SseTagParserTest.kt` — Replace Supertonic tests with Cloud TTS, language gating, and bilingual tag tests.
  - `README.md`, `android/README.md` — Sync documentation.

---

### Task 1: Modular Cloud TTS Contracts, Providers, Normalization Gate, & Supertonic Dependency Removal

**Files:**
- Delete: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/SupertonicModelManager.kt`
- Delete: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/SupertonicTtsEngine.kt`
- Modify: `android/gradle/libs.versions.toml`
- Modify: `android/app/build.gradle.kts`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsEngineMode.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsProvider.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/ElevenLabsTtsProvider.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/FishAudioTtsProvider.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsProviderRegistry.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt`

**Interfaces:**
- Produces:
  - `enum class TtsEngineMode(val key: String, val label: String, val description: String)` (`AUTO`, `ELEVENLABS`, `FISH_AUDIO`, `CLIPS_ONLY`; `fromKey(raw: String?): TtsEngineMode`)
  - `enum class TtsProviderId(val key: String, val label: String)` (`ELEVENLABS`, `FISH_AUDIO`; `fromKey(raw: String?): TtsProviderId?`)
  - `data class SpeechSegment(val text: String, val languageCode: String)`
  - `object TtsLanguagePreset` (`AUTO = "auto"`, `INDONESIAN = "id"`, `JAPANESE = "ja"`, `ENGLISH = "en"`, `QUICK_OPTIONS: List<Pair<String, String>>`, `normalizeCode(raw: String?): String`)
  - `IndonesianTtsNormalizer.normalizeForLanguage(raw: String, languageCode: String): String`
  - `data class TtsProviderConfig(val apiKey: String = "", val voiceId: String = "", val model: String = "", val baseUrl: String = "", val languageCode: String = "")`
  - `data class TtsSynthesisRequest(val text: String, val languageCode: String, val config: TtsProviderConfig)`
  - `data class TtsAudioPayload(val bytes: ByteArray, val extension: String)`
  - `data class TtsProviderSpec(val id: TtsProviderId, val displayName: String, val defaultBaseUrl: String, val defaultModel: String, val defaultVoiceId: String, val defaultLanguageCode: String, val requiresVoiceId: Boolean, val apiKeyPlaceholder: String, val voiceIdPlaceholder: String, val modelPlaceholder: String, val baseUrlPlaceholder: String)`
  - `interface TtsProvider` (`val id: TtsProviderId`, `val spec: TtsProviderSpec`, `fun isConfigured(config: TtsProviderConfig): Boolean`, `fun supportsLanguageCode(model: String): Boolean`, `suspend fun synthesize(httpClient: OkHttpClient, request: TtsSynthesisRequest): Result<TtsAudioPayload>`, `fun buildTestSampleText(languageCode: String, profileName: String): String`)
  - `object ElevenLabsTtsProvider : TtsProvider` (companion/internal helpers `buildStreamUrl(rawBase: String, voiceId: String): String`, `buildRequestJson(text: String, modelId: String, languageCode: String): String`, `parseErrorMessage(statusCode: Int, rawBody: String): String`)
  - `object FishAudioTtsProvider : TtsProvider` (internal helpers `buildRequestJson(text: String, voiceId: String): String`, `parseErrorMessage(statusCode: Int, rawBody: String): String`)
  - `object TtsProviderRegistry` (`val providers: List<TtsProvider>`, `fun get(id: TtsProviderId): TtsProvider`, `fun resolveCandidates(mode: TtsEngineMode, configProvider: (TtsProviderId) -> TtsProviderConfig): List<Pair<TtsProvider, TtsProviderConfig>>`)

- [ ] **Step 1: Update `TtsAudioHelpersTest.kt` to remove Supertonic tests and write failing tests for the new Cloud TTS contracts**
  Replace all Supertonic/WAV-DSP test methods in `TtsAudioHelpersTest.kt` with tests asserting:
  - `ttsEngineModeFromKeyParsesCloudModesAndMapsLegacyLocalModesToAuto`: `"auto" -> AUTO`, `"elevenlabs" -> ELEVENLABS`, `"fish_audio" -> FISH_AUDIO`, `"clips_only" -> CLIPS_ONLY`, `"supertonic" -> AUTO`, `"android_tts" -> AUTO`, `null -> AUTO`.
  - `languageGatedNormalizationOnlyExpandsIndonesian`: `IndonesianTtsNormalizer.normalizeForLanguage("**Harga**: Rp 25.000 pada 14:30", "id")` -> `"Harga: dua puluh lima ribu rupiah pada jam empat belas lewat tiga puluh"`; with `"en"` or `"ja"` or `"auto"`, `"**Price**: $10 at 14:30"` -> `"Price: $10 at 14:30"` (markdown stripped, numbers/symbols preserved).
  - `elevenLabsProviderBuildsUrlLanguagePayloadAndErrorMessages`: tests `ElevenLabsTtsProvider.buildStreamUrl`, `buildRequestJson("Halo", "eleven_flash_v2_5", "id")` includes `"language_code":"id"`, `buildRequestJson("Hello", "eleven_flash_v2_5", "en")` includes `"language_code":"en"`, `buildRequestJson("Mixed", "eleven_flash_v2_5", "auto")` omits `"language_code"`, `buildRequestJson("Halo", "eleven_multilingual_v2", "id")` omits `"language_code"`, and `parseErrorMessage(402, ...)` returns `"ElevenLabs HTTP 402: Free users cannot use library voices via the API."`.
  - `fishAudioProviderPayloadErrorAndConfigValidation`: tests `FishAudioTtsProvider.isConfigured` (requires non-blank `apiKey` & valid `http/https` baseUrl; blank `voiceId` allowed via default), `buildRequestJson("こんにちは", "")` sets `reference_id` to default and `format` `"mp3"`, and `parseErrorMessage(401, """{"message":"Invalid token"}""")` returns `"Fish Audio HTTP 401: Invalid token"`.
  - `providerRegistryResolvesOrderedCandidatesForAutoAndSpecificModes`: tests `TtsProviderRegistry.resolveCandidates` in `AUTO` (ElevenLabs first, then Fish Audio when configured), `ELEVENLABS` (only ElevenLabs), `FISH_AUDIO` (only Fish Audio), and `CLIPS_ONLY` (empty).

- [ ] **Step 2: Run unit tests to verify the new tests fail before implementation**
  Run (in CI/workstation with JDK 17 + Android SDK): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.TtsAudioHelpersTest" --no-daemon`
  Expected: FAIL (unresolved symbols `TtsProviderId`, `ElevenLabsTtsProvider`, `FishAudioTtsProvider`, `TtsProviderRegistry`, `normalizeForLanguage`).

- [ ] **Step 3: Delete Supertonic files and remove `onnxruntime-android` from Gradle**
  - Delete `SupertonicModelManager.kt` and `SupertonicTtsEngine.kt`.
  - Remove `onnxruntime = "1.21.1"` and `onnxruntime-android = ...` from `android/gradle/libs.versions.toml`.
  - Remove `implementation(libs.onnxruntime.android)` from `android/app/build.gradle.kts`.

- [ ] **Step 4: Refactor `TtsEngineMode.kt` and create `TtsProvider.kt`, `ElevenLabsTtsProvider.kt`, `FishAudioTtsProvider.kt`, and `TtsProviderRegistry.kt`**
  - In `TtsEngineMode.kt`: keep `AUTO`, `ELEVENLABS`, `FISH_AUDIO`, `CLIPS_ONLY` (mapping legacy `"supertonic"`/`"android_tts"` to `AUTO`), remove `SupertonicTuningConfig` and `SupertonicModelStatus`, add `TtsProviderId`, `SpeechSegment`, `TtsLanguagePreset`, and `IndonesianTtsNormalizer.normalizeForLanguage(raw, languageCode)` (when `languageCode.equals("id", ignoreCase = true)` call `normalize(raw)`, otherwise strip markdown/headings/bullets/whitespace without Indonesian number expansion).
  - Implement `TtsProvider.kt` with shared `extractHttpErrorReason(rawBody: String)` JSON parsing (`detail.message`, `detail.status`, `detail`, `message`, `error`) and URL validation helper (`http://`/`https://`).
  - Implement `ElevenLabsTtsProvider.kt`, `FishAudioTtsProvider.kt`, and `TtsProviderRegistry.kt` matching the Interfaces block.

- [ ] **Step 5: Run tests to verify Task 1 passes**
  Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.TtsAudioHelpersTest" --no-daemon`
  Expected: PASS (all tests in `TtsAudioHelpersTest` pass, no Supertonic references remain in `data/audio/TtsEngineMode.kt`).

- [ ] **Step 6: Commit**
  ```bash
  git add -A android/gradle/libs.versions.toml android/app/build.gradle.kts android/app/src/main/java/com/ecosystemku/assistant/data/audio/ android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt
  git commit -m "refactor(tts): add modular Cloud TTS providers and remove Supertonic engine"
  ```

---

### Task 2: Per-Provider Encrypted Storage & Legacy Migration (`ApiKeyStore.kt`)

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/ApiKeyStore.kt`
- Create: `android/app/src/test/java/com/ecosystemku/assistant/data/local/ApiKeyStoreTtsTest.kt`

**Interfaces:**
- Consumes: `TtsProviderId`, `TtsProviderConfig`, `TtsProviderRegistry`, `TtsLanguagePreset` (Task 1)
- Produces:
  - `enum class TtsFieldKind(val keySuffix: String, val title: String, val isSecret: Boolean)` (`API_KEY`, `VOICE_ID`, `MODEL`, `BASE_URL`, `LANGUAGE`)
  - `interface TtsPrefsStorage` (`fun getString(key: String): String?`, `fun putString(key: String, value: String?)`)
  - `data class TtsProviderSnapshot(val providerId: TtsProviderId, val maskedApiKey: String, val voiceId: String, val model: String, val baseUrl: String, val languageCode: String, val isConfigured: Boolean)`
  - Pure JVM helper `internal object TtsConfigStoreLogic` operating on `TtsPrefsStorage` + `encrypt`/`decrypt` lambdas:
    - `fun getField(providerId: TtsProviderId, kind: TtsFieldKind, storage: TtsPrefsStorage, decrypt: (String) -> String): String`
    - `fun setField(providerId: TtsProviderId, kind: TtsFieldKind, value: String, storage: TtsPrefsStorage, encrypt: (String) -> String)`
    - `fun getProviderConfig(providerId: TtsProviderId, storage: TtsPrefsStorage, decrypt: (String) -> String): TtsProviderConfig`
    - `fun displayField(providerId: TtsProviderId, kind: TtsFieldKind, storage: TtsPrefsStorage, decrypt: (String) -> String): String`
  - `ApiKeyStore` methods:
    - `fun getTtsField(providerId: TtsProviderId, kind: TtsFieldKind, context: Context? = appContext): String`
    - `fun setTtsField(providerId: TtsProviderId, kind: TtsFieldKind, value: String, context: Context? = appContext)`
    - `fun getTtsProviderConfig(providerId: TtsProviderId, context: Context? = appContext): TtsProviderConfig`
    - `fun isTtsProviderConfigured(providerId: TtsProviderId, context: Context? = appContext): Boolean`
  - `AiConfigSnapshot.ttsProviders: Map<TtsProviderId, TtsProviderSnapshot>` (and `AiConfigField` cleaned to LLM/Vision fields `LLM_*` + `LLM_VISION_*`).

- [ ] **Step 1: Write failing unit tests in `ApiKeyStoreTtsTest.kt`**
  Using an in-memory `Map<String, String>` implementing `TtsPrefsStorage` and deterministic test `encrypt`/`decrypt` lambdas (`"enc:$it"` / `removePrefix("enc:")`), assert:
  - `perProviderCredentialsAndLanguageAreIsolated`: setting ElevenLabs `API_KEY`, `VOICE_ID`, `MODEL`, `BASE_URL`, `LANGUAGE="en"` and Fish Audio `API_KEY`, `VOICE_ID`, `MODEL`, `BASE_URL`, `LANGUAGE="ja"` keeps all 5 fields completely separate for each provider.
  - `legacyElevenLabsAndFishAudioKeysMigrateOnReadAndCleanOnClear`: pre-populating `"enc_elevenlabs_api_key"`, `"cfg_elevenlabs_voice_id"`, `"enc_tts_api_key"` (or `"enc_fish_audio"`), `"cfg_tts_model"` returns the legacy values via `getProviderConfig`, and calling `setField(..., "")` clears both new and legacy keys.
  - `defaultsApplyWhenOptionalFieldsAreBlank`: empty `LANGUAGE` returns `"id"` for ElevenLabs and `"ja"` for Fish Audio; empty `BASE_URL`/`MODEL` return empty in raw `getField` and display default label in `displayField`.

- [ ] **Step 2: Run unit tests to verify they fail**
  Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.local.ApiKeyStoreTtsTest" --no-daemon`
  Expected: FAIL (`TtsFieldKind`, `TtsPrefsStorage`, `TtsConfigStoreLogic` not found).

- [ ] **Step 3: Refactor `ApiKeyStore.kt`**
  - Remove the 8 old `TTS_*` and `ELEVENLABS_*` enum entries from `AiConfigField` (keeping `LLM_*` and `LLM_VISION_*`), and remove unused `activeHeaders()` if nothing outside `ApiKeyStore` calls it (verified earlier: zero external callers).
  - Add `TtsFieldKind`, `TtsPrefsStorage`, `TtsProviderSnapshot`, `TtsConfigStoreLogic`, and the `ApiKeyStore` wrapper methods + `SharedPreferences`-backed `TtsPrefsStorage`.
  - Update `AiConfigSnapshot` to hold `ttsProviders: Map<TtsProviderId, TtsProviderSnapshot>`.

- [ ] **Step 4: Run tests to verify Task 2 passes**
  Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.local.ApiKeyStoreTtsTest" --no-daemon`
  Expected: PASS.

- [ ] **Step 5: Commit**
  ```bash
  git add android/app/src/main/java/com/ecosystemku/assistant/data/local/ApiKeyStore.kt android/app/src/test/java/com/ecosystemku/assistant/data/local/ApiKeyStoreTtsTest.kt
  git commit -m "refactor(settings): store Cloud TTS credentials and language per provider"
  ```

---

### Task 3: Bilingual Speech Tags, Segment-Safe Streaming, & Language-Aligned Prompting

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/CallSentenceSplitter.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ChatSseClient.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/network/SseTagParserTest.kt`

**Interfaces:**
- Consumes: `SpeechSegment`, `TtsLanguagePreset` (Task 1)
- Produces:
  - `SseTagParser.visibleTextDuringStream(raw: String): String` (strips `[TTS:...]` / `[JA]...` blocks completely AND strips `[TTS_SEG:<lang>]` / `[/TTS_SEG]` wrapper tags while keeping inner text visible; suppresses incomplete `[TTS_SEG:...` / `[/TTS_SEG` / `[TTS:...` brackets at the tail of partial chunks)
  - `SseTagParser.extractSpeechStreamText(raw: String): String` (strips action/expr/open/choices/search/skill/TTS-override tags just like `visibleTextDuringStream`, EXCEPT keeps complete `[TTS_SEG:<lang>]...[/TTS_SEG]` tags intact so `CallSentenceSplitter` emits sentences with segment tags preserved; hides incomplete trailing `[TTS_SEG:...` until closed)
  - `SseTagParser.extractSpeechSegments(raw: String, defaultLanguage: String): List<SpeechSegment>`
  - `CallSentenceSplitter.appendVisible(visibleText: String): List<String>` (does not split inside an open `[TTS_SEG:...]...[/TTS_SEG]` span)
  - `ChatStreamEvent.Done(val text: String, val tts: String, val ttsLanguage: String = "", val toolCalls: List<LlmToolCallDto> = emptyList())`
  - `ChatSseClient.streamChat(..., ttsLanguage: String = "id", ...)` + `ChatSseClient.buildTtsLanguageRule(ttsLanguage: String): String` + `ChatSseClient.splitTextAndTtsTag(full: String): Triple<String, String, String>` (returns `(cleanText, ttsPayload, tagLang)`)
  - `PromptBuildRequest(..., val ttsLanguage: String = "id")`

- [ ] **Step 1: Add failing tests to `SseTagParserTest.kt`**
  Add tests asserting:
  - `ttsSegTagsKeepInnerTextVisibleAndHideIncompleteBracketsDuringStream`:
    - `SseTagParser.visibleTextDuringStream("Bilang [TTS_SEG:en]Could you pass the salt?[/TTS_SEG] ya.")` -> `"Bilang Could you pass the salt? ya."`
    - `SseTagParser.visibleTextDuringStream("Bilang [TTS_SEG:en")` -> `"Bilang"`
    - `SseTagParser.visibleTextDuringStream("Bilang [TTS_SEG:en]Could you[/TTS_")` -> `"Bilang Could you"`
  - `extractSpeechSegmentsSplitsMixedIndonesianAndTargetLanguageSpans`:
    - `SseTagParser.extractSpeechSegments("Artinya sopan: [TTS_SEG:en]Could you pass the salt?[/TTS_SEG] Coba ulangi.", "id")` returns `[SpeechSegment("Artinya sopan:", "id"), SpeechSegment("Could you pass the salt?", "en"), SpeechSegment("Coba ulangi.", "id")]`.
  - `callSentenceSplitterDoesNotSplitInsideOpenTtsSegSpan`:
    - Feeding `"Coba bilang [TTS_SEG:en]Hello! How are you?[/TTS_SEG] artinya apa?"` keeps `[TTS_SEG:en]Hello! How are you?[/TTS_SEG]` intact and never emits a cut with an unclosed `[TTS_SEG:en]`.
  - `splitTextAndTtsTagHandlesGeneralizedTtsAndLegacyJaTags`:
    - `ChatSseClient.splitTextAndTtsTag("Halo Tuan. [TTS:en]Hello Master.[/TTS]")` -> `Triple("Halo Tuan.", "Hello Master.", "en")`
    - `ChatSseClient.splitTextAndTtsTag("Halo Tuan. [JA]こんにちは[/JA]")` -> `Triple("Halo Tuan.", "こんにちは", "ja")`
    - `ChatSseClient.buildTtsLanguageRule("id")` mentions `[TTS_SEG:...]` and does not instruct `[JA]`; `buildTtsLanguageRule("en")` keeps Indonesian response + `[TTS:en]...[/TTS]`; `buildTtsLanguageRule("ja")` keeps Indonesian response + `[TTS:ja]...[/TTS]`.

- [ ] **Step 2: Run tests to verify they fail**
  Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.SseTagParserTest" --no-daemon`
  Expected: FAIL.

- [ ] **Step 3: Implement `SseTagParser.kt`, `CallSentenceSplitter.kt`, `ChatSseClient.kt`, and `RemPromptBuilder.kt`**
  - Update `SseTagParser.kt` regexes & helpers (`TTS_OVERRIDE_STREAM_REGEX`, `TTS_OVERRIDE_CAPTURE_REGEX`, `TTS_SEG_OPEN_REGEX`, `TTS_SEG_CLOSE_REGEX`, `TTS_SEG_BLOCK_REGEX`, `visibleTextDuringStream`, `parseFinal`, `extractSpeechStreamText`, `extractSpeechSegments`).
  - Update `CallSentenceSplitter.kt` to track `[TTS_SEG:...]` nesting depth (`inSegTag`) so punctuation inside `[TTS_SEG:...]...[/TTS_SEG]` waits until `[/TTS_SEG]` closes before breaking.
  - Update `ChatSseClient.kt` to accept `ttsLanguage: String` instead of `includeJapaneseTts: Boolean`, append `buildTtsLanguageRule(ttsLanguage)`, and emit `tts` + `ttsLanguage` in `ChatStreamEvent.Done`.
  - Update `RemPromptBuilder.kt` (`PromptBuildRequest.ttsLanguage` + `CALL_MODE_ADDENDUM` wording when `ttsLanguage` is non-`id`, noting Indonesian text + target TTS tag when `ja`/`en`/custom, or direct Indonesian + `[TTS_SEG:<lang>]` when `id`/`auto`).

- [ ] **Step 4: Run tests to verify Task 3 passes**
  Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.SseTagParserTest" --no-daemon`
  Expected: PASS.

- [ ] **Step 5: Commit**
  ```bash
  git add android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt android/app/src/main/java/com/ecosystemku/assistant/data/network/ChatSseClient.kt android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/CallSentenceSplitter.kt android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt android/app/src/test/java/com/ecosystemku/assistant/data/network/SseTagParserTest.kt
  git commit -m "feat(tts): add bilingual TTS_SEG and TTS language prompt/parser support"
  ```

---

### Task 4: Unified Cloud TTS Playback Engine & Orchestrator Integration

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt`

**Interfaces:**
- Consumes: `TtsProviderRegistry`, `TtsEngineMode`, `TtsProviderId`, `SpeechSegment`, `TtsLanguagePreset`, `IndonesianTtsNormalizer.normalizeForLanguage` (Task 1), `ApiKeyStore.getTtsProviderConfig` (Task 2), `SseTagParser.extractSpeechStreamText` / `extractSpeechSegments`, `ChatSseClient.streamChat(..., ttsLanguage)` (Task 3)
- Produces:
  - `TtsAudioManager`:
    - `var onTtsError: ((String) -> Unit)? = null`
    - `fun getActiveProviderAndConfig(): Pair<TtsProvider, TtsProviderConfig>?`
    - `fun getActiveLanguageCode(): String`
    - `fun getCallEngineLabel(): String` (e.g., `"ElevenLabs · Cloud"`, `"Fish Audio · Cloud"`, `"Klip Bawaan"`, or `"Suara Dibisukan"`)
    - `fun startSpeechStream(inCall: Boolean)` / `enqueueSpeechSentence(sentence: String)` / `finishSpeechStream(tailText: String?, fallbackClip: String? = null)` (synthesizes `SpeechSegment`s via `TtsProviderRegistry.resolveCandidates` with `AUTO` failover across configured providers, streams MP3 bytes directly through `InMemoryWavRegistry` + `ExoPlayer`, invokes `onTtsError` on failure)
    - `fun playTts(text: String, targetLanguage: String = "", needsTranslation: Boolean = false, fallbackClip: String? = null)`
    - `suspend fun playTestSample(providerId: TtsProviderId, profileName: String = ""): Result<Unit>`
  - `RemChatOrchestrator`:
    - Uses `audioManager.getActiveLanguageCode()` (and `audioManager.getActiveProviderAndConfig() != null`) to decide between real-time sentence streaming (`"id"` / `"auto"`) vs. post-turn `[TTS:<lang>]` / translated playback (`"ja"`, `"en"`, custom), both in Chat Mode and Call Mode.

- [ ] **Step 1: Refactor `TtsAudioManager.kt`**
  - Remove all `TextToSpeech`, `UtteranceProgressListener`, `androidPulseJob`, `ensureAndroidTtsReady`, `SupertonicModelManager`, `SupertonicTtsEngine`, `ComponentCallbacks2` (`trimCallback`), `prewarm*`, `onAppBackground`, and disk `tts_*.mp3` temp-file logic (`fetchTtsChunkToFile`).
  - Keep `InMemoryWavRegistry`, `ExoPlayer` with `TeeAudioProcessor(rmsSink)`, `CallAudioRouter`, `playBundledAssetClip`, `playAssetViaMediaPlayer`, `isTtsMuted`, `isClipMuted`, `shouldUseCommunicationStream`.
  - Implement segment-aware Cloud TTS synthesis (`synthesizeAndQueueSegments(segments, myGen, inCall, ignoreMute)`):
    - For each `SpeechSegment`, normalize via `IndonesianTtsNormalizer.normalizeForLanguage(seg.text, seg.languageCode)`, split via `SseTagParser.splitForTts`, synthesize via `TtsProviderRegistry.resolveCandidates(engineMode) { ApiKeyStore.getTtsProviderConfig(it, appContext) }` (trying next configured provider in `AUTO` mode if first fails, returning the detailed `Result` failure if all fail), register bytes in `inMemoryWavRegistry`, and enqueue into `exoPlayer`.
    - When `needsTranslation == true` and `targetLanguage` is non-blank & not `"id"`/`"auto"`, translate cleaned text via `DirectLlmClient.complete` to `targetLanguage` before synthesis.
    - When playback fails in `playTts` or `startSpeechStream`, emit concise error message via `onTtsError?.invoke(errMsg)` and fall back to `playBundledAssetClip(fallbackClip)` in non-call mode.
    - Implement `playTestSample(providerId, profileName): Result<Unit>` reading the provider's saved `TtsProviderConfig`, building a localized sample with `provider.buildTestSampleText(cfg.languageCode, profileName)`, synthesizing, and playing immediately (`ignoreMute = true`).

- [ ] **Step 2: Update `RemChatOrchestrator.kt`**
  - Remove `audioManager.prewarmSupertonicAsync()`.
  - Resolve `hasCloudTts = audioManager.getActiveProviderAndConfig() != null` and `activeTtsLang = audioManager.getActiveLanguageCode()`.
  - Compute `val isStreamingLanguage = activeTtsLang == TtsLanguagePreset.INDONESIAN || activeTtsLang == TtsLanguagePreset.AUTO` and `val streamSpeech = !snap0.isMuted && hasCloudTts && isStreamingLanguage`.
  - Pass `ttsLanguage = if (!snap0.isMuted && hasCloudTts) activeTtsLang else TtsLanguagePreset.INDONESIAN` into `PromptBuildRequest` and `sseClient.streamChat`.
  - During `Delta`: pass `SseTagParser.extractSpeechStreamText(rawAcc.toString())` to `speechSplitter?.appendVisible(...)` (while UI still receives `SseTagParser.visibleTextDuringStream(...)`!).
  - On completion (both `isCallMode` and normal chat):
    - If `streamSpeech` was active and `speechStreamStarted`, flush `SseTagParser.extractSpeechStreamText(finalDoneText.ifBlank { rawAcc.toString() })` tail via `finishSpeechStream`.
    - Otherwise (e.g., foreign `activeTtsLang` like `"ja"`/`"en"` or non-streamed short reply), if `hasCloudTts`, call `audioManager.playTts(text = finalDoneTts.ifBlank { finalReplyText }, targetLanguage = activeTtsLang, needsTranslation = finalDoneTts.isBlank() && !isStreamingLanguage, fallbackClip = fallbackClip)`; if `!hasCloudTts` and not in call mode, play `fallbackClip`.

- [ ] **Step 3: Compile & run unit tests**
  Run: `gradle :app:testDebugUnitTest --no-daemon`
  Expected: Note any compile errors in UI/ViewModel/Backup layers (which are updated in Tasks 5–6) — or verify `TtsAudioHelpersTest` and `SseTagParserTest` stay green once Tasks 5–6 complete.

- [ ] **Step 4: Commit**
  ```bash
  git add android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt
  git commit -m "feat(tts): unify Cloud TTS playback queue and bilingual orchestrator routing"
  ```

---

### Task 5: Unified Settings UI, ViewModel Wiring, & Call Mode WebView Cleanup

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`

**Interfaces:**
- Consumes: `TtsEngineMode`, `TtsProviderId`, `TtsLanguagePreset`, `TtsProviderRegistry` (Task 1), `TtsFieldKind`, `TtsProviderSnapshot`, `ApiKeyStore` (Task 2), `TtsAudioManager` (Task 4)
- Produces:
  - `AsistenUiState` without `supertonicStatus`, `isImportingSupertonic`, `isTestingSupertonic`, `isTestingElevenLabs`; with `inspectedTtsProvider: TtsProviderId`, `isTestingTts: Boolean`, `ttsStatusMessage: String?` (null or concise feedback/error for Setelan).
  - `AsistenViewModel`:
    - `fun selectInspectedTtsProvider(providerId: TtsProviderId)`
    - `fun getTtsFieldValue(providerId: TtsProviderId, kind: TtsFieldKind): String`
    - `fun saveTtsFieldValue(providerId: TtsProviderId, kind: TtsFieldKind, value: String)`
    - `fun testCloudTtsVoice(providerId: TtsProviderId)`
    - Removes `setSupertonicVoice`, `setSupertonicTuning`, `importSupertonicStyleFile`, `importSupertonicZip`, `importSupertonicFolder`, `deleteSupertonicModel`, `testSupertonicVoice`, `testElevenLabsVoice`.
    - Connects `audioManager.onTtsError = { msg -> showBannerMessage(msg) }` in `init`.
  - `SetelanScreen`: single unified **"Suara Rem (Cloud TTS)"** card inside **AI & Suara** subpage.

- [ ] **Step 1: Update `AsistenViewModel.kt` and `AsistenScreen.kt`**
  - Remove all Supertonic fields/imports/methods and `testElevenLabsVoice()` from `AsistenViewModel.kt`.
  - Remove `prewarmPreferredEngineAsync()` calls in `init`, `setTtsEngineMode`, and `setAsistenTabActive`.
  - Remove `stageController.destroyWebView()` in `startCallMode()` and `stageGeneration = it.stageGeneration + 1` in `endCallMode()`, keeping `stageController.setActive(...)` and `callEngineLabel = audioManager.getCallEngineLabel()`.
  - When `ttsEngineMode == ELEVENLABS` or `FISH_AUDIO`, sync `inspectedTtsProvider` to that provider; when `AUTO`, keep `inspectedTtsProvider` selectable.
  - Implement `getTtsFieldValue`, `saveTtsFieldValue` (updates `ApiKeyStore`, refreshes `aiConfig`, refreshes `callEngineLabel`, shows confirmation banner), and `testCloudTtsVoice(providerId)` (sets `isTestingTts = true`, calls `audioManager.playTestSample`, sets `ttsStatusMessage` and `showBannerMessage` with clear success or HTTP/API error reason).
  - In `AsistenScreen.kt`, remove `if (!uiState.isCallModeActive)` around the Live2D `AndroidView` (keeping the WebView alive underneath `RemCallScreen`).

- [ ] **Step 2: Update `SetelanScreen.kt` & `MainActivity.kt`**
  - Remove Supertonic launchers (`supertonicZipLauncher`, `supertonicFolderLauncher`, `supertonicStyleLauncher`), dialogs (`confirmDeleteSupertonic`), callbacks, and the separate ElevenLabs/Fish Audio sections.
  - Build one unified **"Suara Rem (Cloud TTS)"** card in `SetelanScreen.kt` (AI & Suara subpage):
    - **Engine Mode chips:** `Otomatis`, `ElevenLabs`, `Fish Audio`, `Klip Bawaan` + `ttsEngineMode.description`.
    - When `ttsEngineMode != TtsEngineMode.CLIPS_ONLY`:
      - Determine `activeFormProvider`: if `AUTO`, show a compact `TtsProviderRegistry.providers` switcher row (`ElevenLabs` | `Fish Audio`) and use `inspectedTtsProvider`; otherwise use the selected provider (`ELEVENLABS` / `FISH_AUDIO`).
      - Status badge (`Siap` / `Belum Lengkap`) from `aiConfig.ttsProviders[activeFormProvider]?.isConfigured`.
      - Unified field rows (`API Key`, `Voice ID`, `Model`, `Base URL`) opening a clean `RemInputDialog` wired to `onGetTtsFieldValue` / `onSaveTtsFieldValue` with the active provider's `TtsProviderSpec` placeholders and helpers.
      - **Bahasa TTS** selector: quick chips for `Auto (Campuran)` (`auto`), `Indonesia (id)`, `Jepang (ja)`, `Inggris (en)`, plus a `Kustom (…)` chip that opens a `RemInputDialog` to enter any custom ISO/BCP-47 code.
      - Single **Test Suara** button (`onTestCloudTtsVoice(activeFormProvider)`) plus inline status/error pill (`ttsStatusMessage`) when non-null.
    - When `ttsEngineMode == TtsEngineMode.CLIPS_ONLY`: display a concise info box stating only built-in character clips are active.
  - Update `MainActivity.kt` to pass the unified TTS state/callbacks to `SetelanScreen`.

- [ ] **Step 3: Compile & run all unit tests**
  Run: `gradle :app:testDebugUnitTest --no-daemon`
  Expected: PASS (0 compile errors across app & tests).

- [ ] **Step 4: Commit**
  ```bash
  git add android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenScreen.kt android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt
  git commit -m "feat(settings): unify Cloud TTS configuration UI and remove Call Mode WebView swap"
  ```

---

### Task 6: Backup Cleanup, Documentation Sync, & Final Verification

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/backup/EcosystemBackupRepository.kt`
- Modify: `README.md`
- Modify: `android/README.md`

**Interfaces:**
- Consumes: `TtsEngineMode` (Task 1)

- [ ] **Step 1: Remove Supertonic logic from `EcosystemBackupRepository.kt`**
  - Delete `SupertonicVoiceBackupDto`, `SupertonicModelManager` usage, `"supertonic_voice.json"` export, and `"assistant/supertonic_styles/"` ZIP export/import blocks.
  - Keep `importEcosystemZipBytes` harmlessly ignoring `"supertonic_voice.json"` or `"assistant/supertonic_styles/*"` if an old ZIP backup is imported (do not increment `restoredModules` or fail).
  - Verify Cloud Backup (`GoogleDriveBackupClient` / `AsistenViewModel`) uses `exportEcosystemZipBytes` / `importEcosystemZipBytes` and therefore automatically has zero Supertonic artifacts too.

- [ ] **Step 2: Update `README.md` and `android/README.md`**
  - Remove all mentions of Supertonic 3 ONNX, `SupertonicTtsEngine`, `SupertonicModelManager`, `onnxruntime-android`, Android `TextToSpeech`, WebView memory swap, and `supertonic_voice.json`.
  - Document the unified Cloud TTS architecture (`TtsProvider`, `ElevenLabsTtsProvider`, `FishAudioTtsProvider`, `TtsProviderRegistry`), unified Setelan UI with per-provider storage & **Bahasa TTS** selector (`auto`, `id`, `ja`, `en`, custom), bilingual tutor `[TTS_SEG:<lang>]` & `[TTS:<lang>]` pipeline, `InMemoryWavRegistry` + `ExoPlayer` `TeeAudioProcessor` lip-sync, and 43 bundled character clip fallback.

- [ ] **Step 3: Grep for any leftover Supertonic / Android TTS references**
  Run:
  ```bash
  grep -rniE "supertonic|onnxruntime|TextToSpeech|UtteranceProgressListener|prewarm" android/app/src android/app/build.gradle.kts android/gradle/libs.versions.toml README.md android/README.md
  ```
  Expected: 0 matches.

- [ ] **Step 4: Run full unit tests & debug APK build**
  Run: `gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon`
  Expected: All unit tests pass and `:app:assembleDebug` succeeds cleanly.

- [ ] **Step 5: Commit**
  ```bash
  git add android/app/src/main/java/com/ecosystemku/assistant/data/backup/EcosystemBackupRepository.kt README.md android/README.md
  git commit -m "chore(tts): clean Supertonic from backup repository and sync docs"
  ```
