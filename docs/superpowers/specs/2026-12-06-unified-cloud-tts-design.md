# Unified Cloud TTS & Bilingual Tutor Architecture Design

**Date:** 2026-12-06
**Status:** Draft (pending user approval)
**Workspace:** `android/` (`com.ecosystemku.assistant`)

## 1. Intent & Why

Remove all local/system TTS engines (**Supertonic 3 ONNX** and **Android `TextToSpeech`**) from **EcosystemKu (Rem Assistant)** so the app relies exclusively on a clean, modular **Cloud TTS** pipeline (**ElevenLabs** and **Fish Audio**, ready for future providers such as OpenAI `/audio/speech`) while preserving Rem's bundled character voice clips (`.mp3`) for reactions and offline/error fallback.

At the same time, unify the fragmented TTS settings in **Setelan -> AI & Suara** into a single provider-aware form with per-provider secure storage and a **Bahasa TTS** selector. Keep Rem's visible chat text in **Indonesian** by default, while supporting:
1. Full target-language TTS audio (`id`, `ja`, `en`, `auto`, or custom ISO/BCP-47 code) from Indonesian chat responses.
2. **Bilingual Language Tutor mode** (Opsi B): when Rem explains a foreign phrase in Indonesian and includes target-language examples, each segment is synthesized in its own language (`id` for explanation, `en`/`ja`/etc. for example phrases) and queued seamlessly through `ExoPlayer` with real-time Live2D lip-sync.

## 2. Goals, Non-Goals, & Anti-Goals

- **Goals:**
  - Complete removal of `SupertonicTtsEngine`, `SupertonicModelManager`, `onnxruntime-android`, Android `TextToSpeech`, and Supertonic backup/restore artifacts.
  - Clean `TtsProvider` abstraction + registry so new Cloud TTS providers require only a new provider implementation and registration.
  - Unified TTS settings card in `SetelanScreen` with per-provider isolated storage in `ApiKeyStore`, **Bahasa TTS** quick chips (`Auto`, `id`, `ja`, `en`) + custom input, and a unified **Test Suara** button with clear HTTP/API error messages.
  - Bilingual chunk-level routing (`[TTS_SEG:lang]...[/TTS_SEG]` and `[TTS:lang]...[/TTS]` / `[JA]...[/JA]`) synchronized between `RemPromptBuilder`, `ChatSseClient`, `SseTagParser`, `RemChatOrchestrator`, and `TtsAudioManager`.
  - Full preservation of Chat streaming, Call Mode (`RemCallScreen`), `CallAudioRouter` device routing, `TeeAudioProcessor` Live2D lip-sync, bundled character clips, and separate TTS vs. clip mute toggles.
- **Non-Goals:**
  - Adding new third-party providers beyond ElevenLabs and Fish Audio in this refactor (only preparing the modular interface for easy future addition).
  - Changing Speech-to-Text (`SpeechRecognizer` in `RemVoiceInputDialog` / `RemCallScreen`).
  - Backing up secret TTS API keys to ZIP or Google Drive cloud backup.
- **Anti-Goals:**
  - Do not overwrite Provider A's credentials/language when switching to Provider B in Settings.
  - Do not feed non-Indonesian text through `IndonesianTtsNormalizer` (which turns digits/abbreviations into Indonesian words).
  - Do not show raw `[TTS:...]` or `[TTS_SEG:...]` tags in visible chat messages.
  - Do not break `InMemoryWavRegistry` or `ExoPlayer` `TeeAudioProcessor` lip-sync when removing Supertonic.

## 3. Constraints

- **Bundled Voice Clips Preserved:** All 43 `.mp3` clips under `assets/live2d/characters/rem/audio/` and `playBundledAssetClip` / `playAssetViaMediaPlayer` remain intact for touch/idle reactions, chat reactions when TTS is muted/disabled/unconfigured, and fallback when Cloud TTS fails.
- **Audio Pipeline:** Cloud TTS audio bytes are registered in RAM via `InMemoryWavRegistry` (`RoutingAudioDataSourceFactory`) and played via Media3 `ExoPlayer` so `TeeAudioProcessor` (`rmsSink`) continues driving Live2D `mouthLevel` and `CallAudioRouter` continues managing Speaker / Earpiece / Wired / Bluetooth routing.
- **Encrypted Storage:** API keys remain encrypted with AES-256-GCM via Android Keystore in `ApiKeyStore`.
- **Documentation Sync:** `README.md` and `android/README.md` must be updated alongside code changes.

## 4. Approaches Considered

1. **Opsi A — Single-Language TTS per Turn (`[TTS]...[/TTS]` / End Translation):**
   Whole response uses one TTS language. Simple, but breaks bilingual tutor scenarios: either foreign example sentences get Indonesian phonetics (`language_code="id"`), or Indonesian explanations get translated away into English/Japanese.
2. **Opsi B — Chunk-Level Bilingual Language Routing + Multilingual Auto-Detect *(Selected)*:**
   Combines a per-provider **Bahasa TTS** setting (`id`, `ja`, `en`, `auto`, or custom) with segment-level `TtsSynthesisRequest(text, languageCode)`. Single-language mode (`ja`, `en`, custom) produces Indonesian chat text + `[TTS:lang]...[/TTS]` audio; `id` and `auto` stream Indonesian explanations per sentence while `[TTS_SEG:lang]...[/TTS_SEG]` spans (stripped from tag syntax in visible UI, keeping the inner text visible) route foreign example phrases with their target `languageCode` into the same `ExoPlayer` queue.
3. **Opsi C — Omit `language_code` Everywhere (Pure Model Auto-Detect):**
   Relies solely on ElevenLabs/Fish Audio auto-detection. Fails when users explicitly want Indonesian text spoken in Japanese/English (`ja`/`en`), and short foreign phrases embedded in Indonesian sentences often retain an Indonesian accent.

## 5. Architecture & Component Design

### 5.1 Removal of Supertonic 3 & Android TTS

- **Delete files:**
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/SupertonicModelManager.kt`
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/SupertonicTtsEngine.kt`
- **Gradle dependencies:**
  - Remove `implementation(libs.onnxruntime.android)` from `android/app/build.gradle.kts` and `onnxruntime` / `onnxruntime-android` from `android/gradle/libs.versions.toml` (confirmed unused elsewhere).
- **Clean up `TtsAudioManager.kt`:**
  - Remove `supertonicModelManager`, `supertonicEngine`, `trimCallback` (`ComponentCallbacks2`), `androidTts`, `androidTtsInit`, `androidPulseJob`, `lastRangePulseAtMs`, `androidLastUtteranceId`, `prewarmSupertonicAsync()`, `prewarmPreferredEngineAsync()`, `onAppBackground()`, Supertonic import/tuning/test methods, Android TTS listeners/helpers, and `sup_*.wav` cache cleanup.
  - Keep `InMemoryWavDataSource.kt` (`InMemoryWavRegistry` + `RoutingAudioDataSourceFactory`) for RAM playback of Cloud TTS MP3/audio chunks. (Builder may optionally rename or keep the class/file name if preferred; keeping `InMemoryWavRegistry` avoids unnecessary churn.)
- **Remove Call Mode WebView memory-swap:**
  - In `AsistenViewModel.kt`, remove `stageController.destroyWebView()` in `startCallMode()` and remove `stageGeneration = it.stageGeneration + 1` in `endCallMode()`. Keep `stageController.setActive(isForeground && isAsistenTabActive && !inCall)` so the Live2D ticker pauses during calls without destroying/reloading the WebView.
  - In `AsistenScreen.kt`, remove `if (!uiState.isCallModeActive)` around the Live2D `AndroidView` so it stays mounted underneath `RemCallScreen` without reloading on call end.
- **Backup & Restore (`EcosystemBackupRepository.kt`):**
  - Remove `SupertonicVoiceBackupDto`, `"supertonic_voice.json"`, `assistant/supertonic_styles/` ZIP export/import logic, and `SupertonicModelManager` references. Ignore `"supertonic_voice.json"` or `"assistant/supertonic_styles/"` entries gracefully if encountered when importing legacy ZIPs.
  - Retain `asisten_tts_engine_mode` / non-secret TTS preferences only if desired in `asisten.json`, or leave TTS settings local-only like API keys (no Supertonic artifacts anywhere in ZIP or Cloud Backup). *Builder's call: omit `supertonic_voice.json` completely; optionally preserve `ttsEngineMode` in `AsistenBackupWrapperDto` if needed, or keep it purely local.*

### 5.2 Modular Cloud TTS Provider Layer (`data/audio/`)

Introduce a clean provider abstraction so adding future providers (e.g., OpenAI `/audio/speech`) requires no UI or player rewrites:

- **`TtsProviderId` (`enum class`):**
  - `ELEVENLABS(key = "elevenlabs", label = "ElevenLabs")`
  - `FISH_AUDIO(key = "fish_audio", label = "Fish Audio")`
- **`TtsEngineMode` (`enum class` in `TtsEngineMode.kt`):**
  - `AUTO("auto", "Otomatis", ...)` — Tries configured Cloud TTS providers in registry order (`ElevenLabs` -> `Fish Audio`), falling back to bundled clips.
  - `ELEVENLABS("elevenlabs", "ElevenLabs", ...)`
  - `FISH_AUDIO("fish_audio", "Fish Audio", ...)`
  - `CLIPS_ONLY("clips_only", "Klip Bawaan", ...)`
  - `fromKey(raw)` maps legacy `"supertonic"` and `"android_tts"` values to `AUTO`.
- **Provider contracts (`TtsProvider.kt`):**
  - `data class TtsProviderFieldSpec(...)` / defaults (`defaultBaseUrl`, `defaultModel`, `defaultVoiceId`, `defaultLanguageCode`, `requiresVoiceId`, `apiKeyPlaceholder`, `voiceIdPlaceholder`, `modelPlaceholder`, `baseUrlPlaceholder`, `helperHints`).
  - `data class TtsProviderConfig(val apiKey: String, val voiceId: String, val model: String, val baseUrl: String, val languageCode: String)`
  - `data class TtsSynthesisRequest(val text: String, val languageCode: String, val config: TtsProviderConfig)`
  - `data class TtsAudioPayload(val bytes: ByteArray, val extension: String)`
  - `interface TtsProvider`:
    - `val id: TtsProviderId`
    - `val spec: TtsProviderSpec`
    - `fun isConfigured(config: TtsProviderConfig): Boolean`
    - `fun supportsLanguageCode(model: String): Boolean`
    - `suspend fun synthesize(httpClient: OkHttpClient, request: TtsSynthesisRequest): Result<TtsAudioPayload>`
- **`ElevenLabsTtsProvider`:**
  - Endpoint: `{baseUrl}/v1/text-to-speech/{voiceId}/stream?output_format=mp3_44100_128` (preserving existing URL normalization in `buildElevenLabsStreamUrl`).
  - Header: `xi-api-key`, `Accept: audio/mpeg`.
  - Body: `text`, `model_id` (default `eleven_flash_v2_5`), and `language_code` only when `supportsLanguageCode(model)` (`eleven_flash*` / `eleven_turbo_v2_5*`) and `languageCode` is non-blank and not `"auto"`.
  - Error parsing: extracts HTTP status + JSON `detail.message` / `detail` / `message` / truncated body (e.g., `"ElevenLabs HTTP 402: ..."`).
- **`FishAudioTtsProvider`:**
  - Endpoint: `{baseUrl}` (default `https://api.fish.audio/v1/tts`).
  - Headers: `Authorization: Bearer <apiKey>`, `model: <model>` (default `s2.1-pro-free`), `Accept: audio/mpeg`.
  - Body: `text`, `reference_id` (voiceId or default `eb79df9571014449b42bcd869f86fe0a`), `format = "mp3"`. (`supportsLanguageCode` = `false`, because Fish Audio `/v1/tts` infers language from text script; setting `languageCode` drives prompt/translation instead.)
  - Error parsing: extracts HTTP status + JSON `message`/`detail`/`error` or truncated body (e.g., `"Fish Audio HTTP 401: ..."`).
  - Returns `TtsAudioPayload(bytes, "mp3")` directly in RAM (no `tts_*.mp3` temp cache files needed).
- **`TtsProviderRegistry`:**
  - Ordered list of registered `TtsProvider` instances (`[ElevenLabsTtsProvider, FishAudioTtsProvider]`).
  - Resolves active provider(s) for a given `TtsEngineMode` and `Context` (`ApiKeyStore`).

### 5.3 Per-Provider Secure Storage (`ApiKeyStore.kt`)

- Keep `AiConfigField` for LLM & Vision fields (`LLM_*`, `LLM_VISION_*`).
- Add a clean per-provider TTS storage API in `ApiKeyStore` (e.g., `enum class TtsFieldKind { API_KEY, VOICE_ID, MODEL, BASE_URL, LANGUAGE }`):
  - Keys namespaced per `TtsProviderId.key`:
    - Secret `API_KEY` stored encrypted with AES-256-GCM under `enc_tts_<provider>_api_key`.
    - Non-secret fields stored under `cfg_tts_<provider>_<kind>`.
  - **Backward-compatible migration on read:**
    - For `ELEVENLABS`: fallback-read legacy `enc_elevenlabs_api_key`, `cfg_elevenlabs_voice_id`, `cfg_elevenlabs_model`, `cfg_elevenlabs_base_url`; default language `"id"`.
    - For `FISH_AUDIO`: fallback-read legacy `enc_tts_api_key` / `enc_fish_audio`, `cfg_tts_voice_id`, `cfg_tts_model`, `cfg_tts_base_url`; default language `"ja"`.
  - Expose `getTtsProviderConfig(providerId, context)`, `setTtsField(providerId, kind, value, context)`, `displayTtsField(providerId, kind, context)`, and `TtsProviderSnapshot` inside `AiConfigSnapshot` (map keyed by `TtsProviderId`) so switching providers in UI never touches another provider's stored values.

### 5.4 Unified Cloud TTS Settings UI (`SetelanScreen.kt`)

In **Setelan -> AI & Suara**, replace the separate Engine selector + Supertonic card + ElevenLabs card + Fish Audio rows with **one unified "Suara Rem (Cloud TTS)" card**:

1. **Mode / Engine Selector Chips:** `Otomatis`, `ElevenLabs`, `Fish Audio`, `Klip Bawaan` (`TtsEngineMode.entries`), with a concise 1-line description below.
2. **Provider Configuration Area:**
   - When `ELEVENLABS` or `FISH_AUDIO` is selected, edit that provider directly.
   - When `AUTO` is selected, show a compact provider switcher pill (`ElevenLabs` | `Fish Audio`) inside the card so the user can configure either provider without leaving `AUTO` mode, plus a status badge showing which provider is currently prioritized/ready.
   - When `CLIPS_ONLY` is selected, hide cloud fields and show a note that Rem only plays built-in `.mp3` reaction clips.
3. **Single Unified Field Set (for the inspected/selected Cloud Provider):**
   - `API Key` (secret input dialog)
   - `Voice ID`
   - `Model` (showing provider default when empty)
   - `Base URL` (showing provider default when empty)
   - **Bahasa TTS** selector: quick chips for `Auto (Campuran)` (`auto`), `Indonesia (id)`, `Jepang (ja)`, `Inggris (en)`, plus a `Kustom` chip/row opening a short input dialog for any custom language code (e.g., `ko`, `zh`, `fr`).
   - **Single `Test Suara` Button:** Validates config, plays a localized sample phrase via `TtsAudioManager.playTestSample(providerId)`, and displays a clear banner/inline status on error (e.g., HTTP code + short API error message or network timeout).

### 5.5 Bilingual Tutor & Language-Aligned Prompting (Opsi B)

Define a small helper/model `SpeechSegment(val text: String, val languageCode: String)` and `TtsLanguageTarget`:

1. **Resolving Active TTS Language (`RemChatOrchestrator`):**
   - Resolve the effective `TtsProvider` and its configured `languageCode` (`"id"`, `"ja"`, `"en"`, `"auto"`, or custom code).
2. **Prompt Instructions (`RemPromptBuilder` & `ChatSseClient`):**
   - **Visible text rule:** Chat text displayed to the user always remains natural **Indonesian** (Rem persona).
   - **Case 1 — `languageCode == "id"` or `"auto"`:**
     - No end-of-message translation block is requested.
     - Add a concise **Bilingual Tutor Speech Rule** to the system prompt: when Rem teaches/mentions foreign phrases or example sentences (e.g., English or Japanese), wrap *only* the foreign utterance to be spoken in that accent with `[TTS_SEG:<lang>]...[/TTS_SEG]` (for example: `Untuk meminta garam dengan sopan, Tuan bisa bilang "[TTS_SEG:en]Could you pass the salt, please?[/TTS_SEG]"`).
     - `SseTagParser.visibleTextDuringStream()` and `parseFinal()` **strip only the `[TTS_SEG:<lang>]` and `[/TTS_SEG]` markers**, keeping the inner foreign text visible in the chat bubble!
   - **Case 2 — `languageCode` is a specific foreign language (`"ja"`, `"en"`, or custom `<lang>`):**
     - Prompt appends a generalized rule (replacing hardcoded `JA_RULE`): write the visible response in Indonesian as usual, and at the very end append `[TTS:<lang>]<natural translation in target language>[/TTS]` (also recognizing legacy `[JA]...[/JA]` as `[TTS:ja]...[/TTS]`).
     - `SseTagParser.visibleTextDuringStream()` and `parseFinal()` hide `[TTS:...]` / `[JA]...` from the visible chat bubble and extract `ttsOverride` + `ttsLanguage` into `ParsedFinal` / `ChatStreamEvent.Done`.
     - If the LLM omits `[TTS:<lang>]`, `TtsAudioManager` automatically translates the cleaned response to `<lang>` via `DirectLlmClient` before synthesis.
3. **Streaming vs. Post-Turn Playback (`RemChatOrchestrator` & `TtsAudioManager`):**
   - **When active `languageCode` is `"id"` or `"auto"`:**
     - Both Chat Mode and Call Mode stream sentence-by-sentence in real time via `CallSentenceSplitter` -> `TtsAudioManager.startSpeechStream(inCall)` -> `enqueueSpeechSentence(...)` -> `finishSpeechStream(...)`.
     - Notice `CallSentenceSplitter` receives raw/semi-visible text *with* `[TTS_SEG:<lang>]` awareness (or `SseTagParser.extractSpeechSegments(rawChunk, defaultLang)` parses `[TTS_SEG:<lang>]` spans per sentence so each segment carries its exact `languageCode`!). Let's make sure `CallSentenceSplitter` splits on sentence boundaries outside `[TTS_SEG:...]` tags (or `RemChatOrchestrator` buffers unclosed `[TTS_SEG:` tags via `SseTagParser.visibleTextDuringStream` / segment-safe splitter) so a tag is never torn mid-token.
   - **When active `languageCode` is a foreign target (`"ja"`, `"en"`, custom):**
     - Visible text streams in Indonesian immediately, and once the response finishes, `TtsAudioManager.playTts(text = ttsTarget, targetLang = activeLang, needsTranslation = ttsOverride.isBlank(), fallbackClip = fallbackClip)` synthesizes and plays the `[TTS:<lang>]` audio (in both Chat Mode and Call Mode).
4. **Per-Chunk Normalization & Playback (`TtsAudioManager`):**
   - `parseSpeechSegments(text, defaultLang)` splits text containing `[TTS_SEG:<lang>]...[/TTS_SEG]` into ordered `SpeechSegment(text, languageCode)` items.
   - For each `SpeechSegment`:
     - If `segment.languageCode == "id"`, run `IndonesianTtsNormalizer.normalize(segment.text)`.
     - Otherwise, run `cleanTtsText(segment.text)` (markdown/whitespace cleanup only, no Indonesian number expansion).
   - Split long segments via `SseTagParser.splitForTts(...)`, synthesize through the active `TtsProvider` (with `AUTO` failover across configured cloud providers on failure), register bytes in `InMemoryWavRegistry`, and queue sequentially in `ExoPlayer`.
   - On failure: emit a concise, human-readable error message (`lastTtsError` / `onTtsError` callback -> `AsistenViewModel` banner/error state) and fall back to `fallbackClip` in Chat Mode.

### 5.6 Integration, Tests, & Docs

- **Call Mode (`RemCallScreen` / `AsistenViewModel`):**
  - `getCallEngineLabel()` returns `"${provider.displayName} · Cloud"` (e.g., `"ElevenLabs · Cloud"`, `"Fish Audio · Cloud"`), `"Klip Bawaan"`, or `"Suara Dibisukan"`.
  - When `AsistenViewModel` updates TTS settings/mode, `callEngineLabel` refreshes if needed; Call Mode streaming and `CallAudioRouter` + `bargeInCall()` continue working identically.
- **Unit Tests (`TtsAudioHelpersTest.kt`, `SseTagParserTest.kt`):**
  - Remove Supertonic tests from `TtsAudioHelpersTest.kt`.
  - Add tests for:
    - `TtsEngineMode.fromKey` (including `"supertonic"` / `"android_tts"` -> `AUTO`).
    - `ElevenLabsTtsProvider` URL building, `language_code` forwarding (`id`, `en`, omitted on `auto` or `eleven_multilingual_v2`), and error parsing.
    - `FishAudioTtsProvider` request payload and error parsing.
    - `SseTagParser` `[TTS:lang]...[/TTS]`, legacy `[JA]...[/JA]`, and `[TTS_SEG:lang]...[/TTS_SEG]` visible stripping + `SpeechSegment` extraction.
    - `IndonesianTtsNormalizer` still tested for `id` normalization.
- **Documentation:**
  - Update `README.md` and `android/README.md` to remove Supertonic 3 / Android TTS references and document the unified Cloud TTS provider architecture, per-provider settings + language selector, and bilingual tutor `[TTS_SEG]` / `[TTS]` pipeline.

## 6. Decisions Left to Builder

- Exact Compose styling/spacing details within `SetelanScreen.kt`'s unified TTS card (matching existing `SettingsSection` / `ElevatedSurface` / `FlowRow` tokens).
- Whether `InMemoryWavDataSource.kt` keeps its filename/class name (`InMemoryWavRegistry`) or is renamed to `InMemoryAudioDataSource.kt`.
- Whether non-secret `ttsEngineMode` is omitted entirely from `EcosystemBackupRepository` or preserved inside `AsistenBackupWrapperDto` (without any Supertonic fields or files).
