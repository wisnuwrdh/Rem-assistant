# Local Piper TTS (`sherpa-onnx`) & ZIP Model Import Design

**Date:** 2026-12-07
**Status:** Draft (pending user approval)
**Workspace:** `android/` (`com.ecosystemku.assistant`)

## 1. Intent & Why

Add an offline local TTS engine based on **Piper VITS (`sherpa-onnx`)** to **EcosystemKu (Rem Assistant)** so users can import an external voice pack (`rem_piper_android_pack.zip`) at runtime without bloating the base APK size. Once imported, Rem can speak in Indonesian across normal chat, streaming replies, **Mode Telepon (`RemCallScreen`)**, and the **Digital Assistant Overlay** completely offline, with Live2D lip-sync and anti-clipping audio safeguards.

## 2. Goals, Non-Goals, & Anti-Goals

- **Goals:**
  - Integrate `sherpa-onnx` (`v1.12.20` static-link ONNX Runtime AAR) via Gradle (`android/app/libs/`, auto-fetched if absent in CI/Gradle) without committing large native binaries to Git.
  - Extract and validate `rem_piper_android_pack.zip` on `Dispatchers.IO` with **Zip Slip** protection (`canonicalPath` check), atomic staging in a temp folder, and validation for `rem_id.onnx`, `tokens.txt`, and non-empty `espeak-ng-data/`.
  - Persist installed status & model directory path (`File(context.filesDir, "tts_models/rem_id")`) in `asisten_prefs` (`SharedPreferences`) and re-verify + pre-warm on app launch.
  - Add a **Model Suara Lokal (Offline Piper)** management card in **Setelan -> AI & Suara** with status (*"Aktif: rem_id.onnx"* / *"Belum terpasang"*), loading indicator, **Impor Paket Model (.zip)** (`ActivityResultContracts.OpenDocument`), **Test Suara**, and **Hapus Model**.
  - Add `TtsEngineMode.LOCAL_PIPER` and integrate Local Piper into `TtsAudioManager`, `RemChatOrchestrator`, `AsistenViewModel`, and `AssistOverlayViewModel` (both explicit `LOCAL_PIPER` mode and `AUTO` with full runtime failover when Cloud TTS fails/offline).
  - Synthesize via `OfflineTts` (`OfflineTtsVitsModelConfig` calibrated for V2: `noiseScale = 0.45f`, `lengthScale = 1.0f`, `noiseScaleW = 0.6f`, `numThreads = 2..4`), apply `normalizeAudio(samples, 0.94f)` anti-clipping (`<= 0.95f`), and play `22050 Hz` Mono `ENCODING_PCM_FLOAT` through `AudioTrack` while feeding `_mouthLevel` Live2D lip-sync and respecting `CallAudioRouter`.
- **Non-Goals:**
  - Bundling `rem_id.onnx` or `espeak-ng-data` inside APK `assets/`.
  - Modifying existing Cloud TTS providers (`ElevenLabs`, `Fish Audio`) or removing bundled `.mp3` character reaction clips.
  - Exporting the large Piper model inside Ecosystem ZIP / Google Drive backups (local model pack remains independently imported by the user).
- **Anti-Goals:**
  - Never overwrite an existing valid `tts_models/rem_id` directory before validating the newly extracted temp directory.
  - Never use `sherpa-onnx >= 2.0.0` with `dataDir` (because `v2.0.0+` deprecated and ignores `dataDir` / `espeak-ng-data` in `OfflineTtsVitsModelConfig`).
  - Never amplify near-silent/zero buffers (`maxAmp < 1e-4f`) into loud white noise during peak normalization.

## 3. Constraints

- **Library Version & API Alignment:** `sherpa-onnx` `v1.12.20` (`sherpa-onnx-static-link-onnxruntime-1.12.20.aar`) supports `OfflineTtsVitsModelConfig.dataDir` for `espeak-ng-data`. Its Kotlin API names the duration-predictor noise parameter `noiseScaleW` (`0.6f`).
- **Prebuilt AAR Distribution:** `sherpa-onnx` Android AARs are published on GitHub Releases rather than Maven Central/JitPack. `android/app/libs/*.aar` will be gitignored, with a Gradle download task (plus CI caching/fetch in `.github/workflows/android-apk.yml`) so builds remain reproducible without bloating repository history.
- **Audio & Lip-Sync Integration:** `AudioTrack` (`ENCODING_PCM_FLOAT`, `CHANNEL_OUT_MONO`, `22050 Hz` / `audio.sampleRate`) must honor `CallAudioRouter.requiresCommunicationUsage` (`USAGE_VOICE_COMMUNICATION` vs `USAGE_MEDIA`), update `_isSpeaking` and `_isCallAudioBusy`, and emit `_mouthLevel` (`0f..1f`) using the same `-40 dB .. -14 dB` logarithmic RMS envelope used by `ExoPlayer`'s `rmsSink`.
- **Documentation Sync:** `README.md` and `android/README.md` must be updated alongside implementation.

## 4. Approaches Considered

1. **Audio Playback — Opsi A: Direct `AudioTrack` (`ENCODING_PCM_FLOAT`) + Manual RMS Lip-Sync *(Selected)***
   - Streams normalized `FloatArray` directly to `AudioTrack` in small frames (512 samples ≈ 23 ms at 22050 Hz) on `Dispatchers.IO`, updating `_mouthLevel` in real time as frames are written and stopping immediately on `stopTts()`.
   - *Trade-off:* Requires managing `AudioTrack` lifecycle, `CallAudioRouter` `AudioAttributes`, and RMS calculation alongside `ExoPlayer`, vs zero WAV-encoding overhead and exact adherence to `AudioTrack` `FloatArray` requirement.
2. **Audio Playback — Opsi B: Encode `FloatArray` to In-Memory WAV + `ExoPlayer`**
   - Wraps normalized samples into WAV bytes inside `InMemoryWavRegistry` and reuses `ExoPlayer` + `TeeAudioProcessor`.
   - *Trade-off:* Reuses `ExoPlayer` queue/processor automatically, but adds WAV encoding overhead and bypasses direct `AudioTrack` `FloatArray` streaming requested by the spec.
3. **Mode Integration — Explicit `LOCAL_PIPER` + `AUTO` Full Runtime Failover *(Selected)***
   - `TtsEngineMode.LOCAL_PIPER` forces offline Piper synthesis.
   - `TtsEngineMode.AUTO` tries configured Cloud TTS (`ElevenLabs` -> `Fish Audio`); if no Cloud provider is configured **or** Cloud fails at runtime before any Cloud audio has been queued/played, it seamlessly fails over to `LOCAL_PIPER` (if installed) using the Indonesian text, and only falls back to bundled `.mp3` clips (or surfaces the error banner) if Local Piper is not installed or also fails.

## 5. Architecture & Component Design

### 5.1 Gradle, ProGuard, & CI Setup
- `.gitignore`: ignore `android/app/libs/*.aar` (keep directory tracked via `.gitkeep` if needed).
- `android/app/build.gradle.kts`:
  - Add `implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar"))))` (or explicit `sherpa-onnx-static-link-onnxruntime-1.12.20.aar`).
  - Register a Gradle task `ensureSherpaOnnxAar` wired before `preBuild` that downloads `sherpa-onnx-static-link-onnxruntime-1.12.20.aar` from `https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.20/sherpa-onnx-static-link-onnxruntime-1.12.20.aar` into `app/libs/` only if missing (and verifies non-zero size / SHA-256).
- `android/app/proguard-rules.pro`: add `-keep class com.k2fsa.sherpa.onnx.** { *; }` so JNI classes/fields survive minification if enabled later.
- `.github/workflows/android-apk.yml`: cache `android/app/libs` (or let `ensureSherpaOnnxAar` fetch it during CI build).

### 5.2 `LocalPiperModelStore` (`data/audio/LocalPiperModelStore.kt`)
- **Paths & Prefs:**
  - `targetDir = File(context.filesDir, "tts_models/rem_id")`
  - `prefs` (`asisten_prefs`):
    - `local_piper_installed` (`Boolean`)
    - `local_piper_model_dir` (`String`)
- **State Model (`LocalPiperModelStatus`):**
  - `isInstalled: Boolean`
  - `modelDirPath: String?`
  - `modelFileSizeBytes: Long`
  - `displayLabel: String` (`"Aktif: rem_id.onnx"` when valid, `"Belum terpasang"` otherwise)
- **ZIP Import (`suspend fun importFromUri(uri: Uri): Result<LocalPiperModelStatus>` on `Dispatchers.IO`):**
  1. Create clean staging directory `File(context.filesDir, "tts_models/.staging_${System.currentTimeMillis()}")`.
  2. Open `context.contentResolver.openInputStream(uri)` with `ZipInputStream(BufferedInputStream(stream))`.
  3. Extract entries safely:
     - Resolve `val destFile = File(stagingDir, entry.name)` and verify `destFile.canonicalPath.startsWith(stagingDir.canonicalPath + File.separator)` (rejecting any path traversal / Zip Slip attempt immediately).
     - Ignore macOS metadata (`__MACOSX/`, `._*`).
  4. **Required Asset Validation (with single-root unwrap support, *designer's call*):**
     - Check `stagingDir` directly for `rem_id.onnx`, `tokens.txt`, and `espeak-ng-data/`.
     - If not at root and `stagingDir` contains exactly one subdirectory, inspect that single subdirectory as `resolvedRoot` (handles ZIPs packed with an outer folder).
     - Verify:
       - `rem_id.onnx` exists, is a regular file, and `length() > 0L`.
       - `tokens.txt` exists, is a regular file, and `length() > 0L`.
       - `espeak-ng-data` exists, is a directory, and contains at least one file recursively.
     - If validation fails: delete `stagingDir` recursively and return `Result.failure(IllegalArgumentException(...))` listing specifically which required files/folders are missing.
  5. **Atomic Swap:**
     - Invoke caller's `onBeforeReplace()` (unloads active `OfflineTts` native pointer).
     - Move old `tts_models/rem_id` aside to a backup temp folder if present, move/copy `resolvedRoot` into `tts_models/rem_id`, delete backup & `stagingDir`.
     - Persist `local_piper_installed = true` and `local_piper_model_dir = targetDir.absolutePath` in `asisten_prefs`.
- **Startup Check & Removal:**
  - `readStatus()`: checks `asisten_prefs` + verifies `rem_id.onnx`, `tokens.txt`, and non-empty `espeak-ng-data/` on disk; if disk files are missing despite pref flag, resets prefs cleanly.
  - `deleteModel()`: unloads engine, deletes `tts_models/rem_id` recursively, clears prefs.

### 5.3 `LocalPiperTtsEngine` & Anti-Clipping (`data/audio/LocalPiperTtsEngine.kt`)
- **Thread-Safe Engine Lifecycle (`Mutex`):**
  - `ensureInitialized(modelDir: File): Result<OfflineTts>` on `Dispatchers.IO`:
    - Reuses existing `OfflineTts` if already initialized for the same `modelDir.absolutePath`.
    - Otherwise releases old instance (`free()`), builds:
      ```kotlin
      val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
      val config = OfflineTtsConfig(
          model = OfflineTtsModelConfig(
              vits = OfflineTtsVitsModelConfig(
                  model = File(modelDir, "rem_id.onnx").absolutePath,
                  tokens = File(modelDir, "tokens.txt").absolutePath,
                  dataDir = File(modelDir, "espeak-ng-data").absolutePath,
                  noiseScale = 0.45f,
                  lengthScale = 1.0f,
                  noiseScaleW = 0.6f
              ),
              numThreads = threads,
              debug = false,
              provider = "cpu"
          )
      )
      ```
    - Instantiates `OfflineTts(assetManager = null, config = config)`.
  - `unload()`: acquires mutex, calls `tts.free()`, sets reference to `null`.
- **Synthesis & Normalization:**
  - `synthesize(cleanText: String): Result<LocalPiperAudio>` on `Dispatchers.IO`:
    - Calls `tts.generate(text = cleanText, sid = 0, speed = 1.0f)`.
    - Applies `normalizeAudio(samples, targetPeak = 0.94f)` (pure top-level/helper function in `LocalPiperAudioHelpers` for unit testing).
    - **Silence guard inside `normalizeAudio` (*designer's call*):** if `samples.isEmpty()` return `samples`; compute `maxAmp = samples.maxOf { abs(it) }` — if `maxAmp < 1e-4f`, return `samples` unmodified (prevents amplifying silent tail noise); otherwise scale by `gain = targetPeak / maxAmp` (guaranteeing peak `0.94f < 0.95f`).
    - Returns `LocalPiperAudio(samples = normalized, sampleRate = audio.sampleRate.takeIf { it > 0 } ?: 22050)`.

### 5.4 `TtsAudioManager`, `TtsEngineMode`, & `RemChatOrchestrator`
- **`TtsEngineMode`:**
  - Add `LOCAL_PIPER(key = "local_piper", label = "Lokal (Piper)", description = "Mesin TTS offline lokal Piper (sherpa-onnx) tanpa internet.")`.
  - Update `AUTO` description to reflect Cloud TTS priority + Local Piper offline fallback + bundled clips.
  - `fromKey`: recognize `"local_piper"`; legacy `"supertonic"` / `"android_tts"` continue mapping to `AUTO`.
- **`TtsAudioManager`:**
  - Owns `LocalPiperModelStore` and `LocalPiperTtsEngine` (plus `Dispatchers.IO` synthesis & `AudioTrack` streaming playback).
  - **Engine Resolution & Runtime Failover:**
    - `LOCAL_PIPER`: routes directly to Local Piper (if installed), else bundled clips fallback.
    - `ELEVENLABS` / `FISH_AUDIO`: Cloud-only for the selected provider (unchanged).
    - `CLIPS_ONLY`: bundled clips only (unchanged).
    - `AUTO`:
      - If Cloud candidates exist: attempts Cloud synthesis first (`ElevenLabs` -> `Fish Audio`). On initial failure (e.g., offline / network timeout / HTTP error while `anyAudioQueued == false`) and `localPiperModelStore.readStatus().isInstalled`: automatically fails over at runtime to Local Piper using `fallbackIndonesianText` (normalizing via `IndonesianTtsNormalizer.normalize(...)`), plays through `AudioTrack`, and suppresses the Cloud error banner (`onTtsError` is only invoked if Local Piper is not installed or also fails — *designer's call*).
      - In `startSpeechStream(inCall)`: if the very first Cloud sentence batch fails before `anyAudioQueued`, switches the remainder of the stream (`streamSwitchedToLocalPiper = true`) to Local Piper + `AudioTrack` seamlessly (closing/ignoring `ExoPlayer` for that turn and playing the accumulated sentence text + subsequent channel sentences through Piper).
      - If no Cloud candidates exist and Local Piper is installed: routes directly to Local Piper.
  - **Orchestrator & UI Readiness Helpers (`RemChatOrchestrator`):**
    - `isSpeechTtsReady(): Boolean` (true when Cloud TTS candidate exists OR Local Piper is installed in `AUTO`/`LOCAL_PIPER` mode).
    - `isLocalPiperPrimary(): Boolean` (true when `engineMode == LOCAL_PIPER` with valid model, or `AUTO` with no Cloud TTS configured and valid model).
    - `getActiveLanguageCode()`: returns `TtsLanguagePreset.INDONESIAN` when `isLocalPiperPrimary()` is true.
    - `getCallEngineLabel()`: returns `"Lokal · Piper"` when `isLocalPiperPrimary()`, `"${active.first.spec.displayName} · Cloud"` when Cloud is primary, and `"Klip Bawaan"` otherwise.
    - In `RemChatOrchestrator`: pass `fallbackIndonesianText = finalSpeechStreamable` to `playTts(...)` so even when Cloud TTS was configured with a foreign language (`ja`/`en`) and fails at runtime in `AUTO` mode, Local Piper receives clean Indonesian text rather than foreign text.
  - **`AudioTrack` Streaming & Lip-Sync:**
    - Helper `playPcmFloatBlocking(gen: Int, samples: FloatArray, sampleRate: Int, inCall: Boolean)` running on `Dispatchers.IO`:
      - Reuses/creates an `AudioTrack` (`AudioFormat.ENCODING_PCM_FLOAT`, `AudioFormat.CHANNEL_OUT_MONO`, `sampleRate`, `AudioTrack.MODE_STREAM`) with `AudioAttributes` matching `callAudioRouter.requiresCommunicationUsage.value` (`USAGE_VOICE_COMMUNICATION` vs `USAGE_MEDIA`) and `CONTENT_TYPE_SPEECH`.
      - Writes slices of `512` floats (~23 ms at 22050 Hz) while `myGen == playbackGen.get()` and coroutine is active.
      - Computes RMS of each slice and updates `_mouthLevel` using the identical logarithmic `-40 dB .. -14 dB` smoothing curve as `rmsSink`, plus `_isSpeaking` and `_isCallAudioBusy`.
      - Stops/releases `AudioTrack` cleanly on completion, cancellation, error, or `stopTtsImmediateInternal()`.
    - Both `playTts(...)` and `startSpeechStream(...)` normalize Indonesian text via `IndonesianTtsNormalizer.normalize(...)` before calling `LocalPiperTtsEngine.synthesize(...)`.
  - **Lifecycle:**
    - `prewarmLocalPiperIfReady()` called asynchronously on ViewModel init (`AsistenViewModel` & `AssistOverlayViewModel`) when the model is installed and `engineMode` is `LOCAL_PIPER` or `AUTO` (so both primary Piper and `AUTO` runtime failover start without cold-load delay).
    - `reloadLocalPiperModel()` called after successful ZIP import to re-initialize `OfflineTts` immediately; `deleteLocalPiperModel()` unloads engine, clears files/prefs, and updates `callEngineLabel`.
    - `release()` stops any active `AudioTrack` and calls `localPiperEngine.unload()`.

### 5.5 Setelan UI (`SetelanScreen.kt`) & ViewModel Wiring
- **State in `AsistenUiState`:**
  - `localPiperStatus: LocalPiperModelStatus`
  - `isImportingLocalPiper: Boolean = false`
  - `localPiperError: String? = null`
- **UI in `SetelanScreen` (`AI & Suara` sub-page):**
  - `Lokal (Piper)` chip appears automatically via `TtsEngineMode.entries`.
  - Add a dedicated **Model Suara Lokal (Offline Piper)** card inside the TTS section (visible regardless of `ttsEngineMode` so users can import/manage the model anytime, and highlighted when `LOCAL_PIPER` is active):
    - Header + status badge (*"Aktif: rem_id.onnx"* in green or *"Belum terpasang"* in muted/warning).
    - Loading row (`LinearProgressIndicator` + *"Mengekstrak & memvalidasi model..."*) while `isImportingLocalPiper` is true.
    - Error banner in `SemanticDanger` if `localPiperError` is non-null.
    - Action buttons:
      - **Impor Paket Model (.zip)** using `rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument())` launched with `arrayOf("application/zip", "application/x-zip-compressed", "*/*")`.
      - **Test Suara** (enabled when installed and not importing/testing) calling `onTestLocalPiperVoice()`.
      - **Hapus Model** (visible when installed, disabled while importing) with confirmation dialog (`RemAlertDialog`) calling `onDeleteLocalPiperModel()`.
- **`AssistOverlayViewModel`:** also reloads `ttsEngineMode` and uses the updated `TtsAudioManager` (pre-warming Piper if active) so the Digital Assistant Overlay speaks with Local Piper too.

### 5.6 Testing Strategy
- JVM Unit Tests (`app/src/test/java/com/ecosystemku/assistant/data/audio/`):
  - `LocalPiperAudioHelpersTest`:
    - `normalizeAudio` peak scaling (`<= 0.95f`, default `0.94f`), empty array, silence floor guard (`< 1e-4f`), negative-peak symmetry.
    - `TtsEngineMode.fromKey("local_piper")` parsing.
    - Thread count clamping (`2..4`).
  - `LocalPiperZipExtractorTest`:
    - Valid ZIP extraction (flat root & single wrapper folder) with `rem_id.onnx`, `tokens.txt`, `espeak-ng-data/...`.
    - Zip Slip attack (`../../evil.txt`) rejected cleanly without touching destination.
    - Missing `rem_id.onnx`, missing `tokens.txt`, or empty/missing `espeak-ng-data` fails validation, removes temp staging folder, and preserves any pre-existing valid model in `tts_models/rem_id`.
- Build & Verification:
  - Run `:app:testDebugUnitTest` and `:app:assembleDebug` (after fetching `.aar`) to verify compilation, unit tests, and APK packaging.
