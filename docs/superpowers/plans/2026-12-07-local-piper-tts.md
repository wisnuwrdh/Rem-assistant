# Local Piper TTS (`sherpa-onnx`) & ZIP Model Import Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Integrate offline local Piper VITS TTS (`sherpa-onnx` `v1.12.20`) with runtime `.zip` model pack import, Zip Slip protection, calibrated V2 inference, peak-normalized `AudioTrack` playback, Live2D lip-sync, and full `AUTO` runtime failover across Chat, Call Mode, and Assist Overlay.

**Architecture:** Isolate ZIP extraction/validation/persistence in `LocalPiperModelStore` (pure Kotlin `LocalPiperZipExtractor` + `LocalPiperPrefs` interface for JVM testability) and `OfflineTts` lifecycle/synthesis/peak-normalization in `LocalPiperTtsEngine`. Wire both into `TtsAudioManager` (streaming normalized `FloatArray` through `AudioTrack` `ENCODING_PCM_FLOAT` with logarithmic RMS `_mouthLevel` updates and `CallAudioRouter` `AudioAttributes`), `RemChatOrchestrator` (runtime failover with Indonesian fallback text), `AsistenViewModel`/`AssistOverlayViewModel`, and `SetelanScreen`.

**Tech Stack:** Kotlin 2.0.21, Jetpack Compose + Material 3, `sherpa-onnx-static-link-onnxruntime-1.12.20.aar` (`com.k2fsa.sherpa.onnx.OfflineTts`), Android `AudioTrack` (`ENCODING_PCM_FLOAT`), `ActivityResultContracts.OpenDocument`, JUnit 4 (`junit:junit:4.13.2`).

**Spec:** `docs/superpowers/specs/2026-12-07-local-piper-tts-design.md`

## Global Constraints

- Minimum Android SDK 26, compile/target SDK 35, Java 17 (`android/app/build.gradle.kts`).
- Use `sherpa-onnx` `v1.12.20` (`sherpa-onnx-static-link-onnxruntime-1.12.20.aar`), never `v2.0.0+` (which deprecated/ignores `dataDir` for `espeak-ng-data`).
- Model extraction directory must be `File(context.filesDir, "tts_models/rem_id")` and required assets are `rem_id.onnx`, `tokens.txt`, and non-empty `espeak-ng-data/`.
- `OfflineTtsVitsModelConfig` calibrated V2 parameters: `noiseScale = 0.45f`, `lengthScale = 1.0f`, `noiseScaleW = 0.6f`, `numThreads = 2..4`.
- Anti-clipping peak normalization: `normalizeAudio(samples, targetPeak = 0.94f)` keeping peak amplitude `<= 0.95f` before writing `AudioTrack` (`22050 Hz`, Mono, `ENCODING_PCM_FLOAT`) and driving Live2D `_mouthLevel`.
- Pure JVM unit tests (`junit:junit:4.13.2`) without Robolectric or Android framework mocks; keep ZIP/normalization/state logic pure Kotlin or interface-abstracted.
- Preserve all 43 bundled character `.mp3` clips, Cloud TTS providers (`ElevenLabs`, `Fish Audio`), `CallAudioRouter`, and separate `isTtsMuted` vs `isClipMuted` toggles.
- Update `README.md` and `android/README.md` alongside implementation.

## Review Focus

- **Zip Slip path traversal (`../../evil.txt`) inside imported `.zip`:** Must throw `SecurityException` / `IllegalArgumentException` and clean up staging without writing outside staging dir. (Pinned by test in Task 2.)
- **ZIP with a single top-level wrapper folder (`rem_piper_android_pack/rem_id.onnx`, ...):** Must unwrap single subdirectory cleanly and install into `tts_models/rem_id/`. (Pinned by test in Task 2.)
- **Incomplete/corrupt ZIP import when an existing valid model is already installed:** Must delete staging temp folder, return descriptive error, and leave existing `tts_models/rem_id` intact. (Pinned by test in Task 2.)
- **Stale preferences when model files are manually deleted on disk:** `readStatus()` must detect missing `rem_id.onnx`/`tokens.txt`/`espeak-ng-data`, reset prefs to uninstalled, and report `"Belum terpasang"`. (Pinned by test in Task 2.)
- **Silent or near-zero PCM buffer (`maxAmp < 1e-4f`) passed to `normalizeAudio`:** Must return untouched samples instead of scaling numerical noise up to `0.94f`. (Pinned by test in Task 3.)

---

## File Structure

- **Create:**
  - `android/app/libs/.gitkeep` — Track `libs/` directory while keeping downloaded `.aar` out of Git.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/LocalPiperModelStore.kt` — `LocalPiperModelStatus`, `LocalPiperPrefs`, `LocalPiperZipExtractor`, and `LocalPiperModelStore`.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/LocalPiperTtsEngine.kt` — `LocalPiperAudio`, `LocalPiperAudioHelpers` (`normalizeAudio`, `resolveNumThreads`, `computeRmsDbMouthLevel`), and `LocalPiperTtsEngine` (`OfflineTts` mutex-guarded lifecycle).
  - `android/app/src/test/java/com/ecosystemku/assistant/data/audio/LocalPiperModelStoreTest.kt` — JVM tests for ZIP extraction, Zip Slip, validation, atomic swap, stale pref self-heal, and delete.
  - `android/app/src/test/java/com/ecosystemku/assistant/data/audio/LocalPiperAudioHelpersTest.kt` — JVM tests for `normalizeAudio`, silence guard, thread clamping, and RMS lip-sync curve.
- **Modify:**
  - `.gitignore` — Ignore `android/app/libs/*.aar`.
  - `android/app/build.gradle.kts` — Add `libs/*.aar` dependency + `ensureSherpaOnnxAar` download task wired before `preBuild`.
  - `android/app/proguard-rules.pro` — Keep `com.k2fsa.sherpa.onnx.**`.
  - `.github/workflows/android-apk.yml` — Cache `android/app/libs` for faster CI builds.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsEngineMode.kt` — Add `TtsEngineMode.LOCAL_PIPER` and update `AUTO` description.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsProviderRegistry.kt` — Handle `TtsEngineMode.LOCAL_PIPER` in `resolveCandidates`.
  - `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt` — Integrate `LocalPiperModelStore`, `LocalPiperTtsEngine`, `AudioTrack` `ENCODING_PCM_FLOAT` playback + `_mouthLevel`, `AUTO` runtime failover, `playLocalPiperTestSample`, `importLocalPiperModel`, `deleteLocalPiperModel`, `prewarmLocalPiperIfReady`.
  - `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt` — Use `audioManager.isSpeechTtsReady()`, `audioManager.isLocalPiperPrimary()`, and pass `fallbackIndonesianText = finalSpeechStreamable` to `playTts`.
  - `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt` — Add `localPiperStatus`, `isImportingLocalPiper`, `localPiperError`, import/delete/test actions, and pre-warm.
  - `android/app/src/main/java/com/ecosystemku/assistant/ui/assist/AssistOverlayViewModel.kt` — Pre-warm Local Piper in `reloadPrefs()` when active.
  - `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt` & `MainActivity.kt` — Add **Model Suara Lokal (Offline Piper)** card, `OpenDocument` launcher, loading/status/error UI, and delete confirmation dialog.
  - `android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt` — Add tests for `TtsEngineMode.LOCAL_PIPER` & `TtsProviderRegistry`.
  - `README.md`, `android/README.md` — Sync documentation.

---

### Task 1: Gradle AAR Auto-Fetch, ProGuard, CI, & `TtsEngineMode.LOCAL_PIPER`

**Files:**
- Create: `android/app/libs/.gitkeep`
- Modify: `.gitignore`
- Modify: `android/app/build.gradle.kts`
- Modify: `android/app/proguard-rules.pro`
- Modify: `.github/workflows/android-apk.yml`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsEngineMode.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsProviderRegistry.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt`

**Interfaces:**
- Produces:
  - `TtsEngineMode.LOCAL_PIPER(key = "local_piper", label = "Lokal (Piper)", description = ...)`
  - `TtsEngineMode.fromKey("local_piper") -> TtsEngineMode.LOCAL_PIPER`
  - `TtsProviderRegistry.resolveCandidates(TtsEngineMode.LOCAL_PIPER, ...) -> emptyList()`
  - Gradle task `ensureSherpaOnnxAar` ensuring `android/app/libs/sherpa-onnx-static-link-onnxruntime-1.12.20.aar` exists before `preBuild`.

- [ ] **Step 1: Add failing test for `TtsEngineMode.LOCAL_PIPER` in `TtsAudioHelpersTest.kt`**

Update `ttsEngineModeFromKeyParsesCloudModesAndMapsLegacyLocalModesToAuto` and `providerRegistryResolvesOrderedCandidatesForAutoAndSpecificModes` to assert:
```kotlin
assertEquals(TtsEngineMode.LOCAL_PIPER, TtsEngineMode.fromKey("local_piper"))
assertEquals(TtsEngineMode.LOCAL_PIPER, TtsEngineMode.fromKey(" LOCAL_PIPER "))
```
and that `TtsProviderRegistry.resolveCandidates(TtsEngineMode.LOCAL_PIPER) { ... }` returns `emptyList()`.

- [ ] **Step 2: Verify the new test fails before updating `TtsEngineMode` / `TtsProviderRegistry`**

Run (in CI/workstation): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.TtsAudioHelpersTest" --no-daemon`
Expected: FAIL with unresolved reference `LOCAL_PIPER`.

- [ ] **Step 3: Configure `.gitignore`, `android/app/libs/.gitkeep`, `build.gradle.kts`, `proguard-rules.pro`, and `android-apk.yml`**

- Add `android/app/libs/*.aar` to `.gitignore` and create empty `android/app/libs/.gitkeep`.
- In `android/app/build.gradle.kts`:
  - Add `implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar"))))` in `dependencies`.
  - Register `tasks.register("ensureSherpaOnnxAar")` downloading `https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.20/sherpa-onnx-static-link-onnxruntime-1.12.20.aar` to `layout.projectDirectory.file("libs/sherpa-onnx-static-link-onnxruntime-1.12.20.aar")` if missing or `< 1_000_000` bytes (atomic `.tmp` -> renameTo), and wire `tasks.named("preBuild").configure { dependsOn("ensureSherpaOnnxAar") }`.
- In `android/app/proguard-rules.pro`: add `-keep class com.k2fsa.sherpa.onnx.** { *; }`.
- In `.github/workflows/android-apk.yml`: add `actions/cache@v4` for `android/app/libs` keyed on `sherpa-onnx-static-link-onnxruntime-1.12.20`.

- [ ] **Step 4: Update `TtsEngineMode.kt` and `TtsProviderRegistry.kt`**

- Add `LOCAL_PIPER` enum entry in `TtsEngineMode` and update `AUTO` description to mention Local Piper fallback.
- Add `TtsEngineMode.LOCAL_PIPER -> emptyList()` branch in `TtsProviderRegistry.resolveCandidates`.

- [ ] **Step 5: Run `TtsAudioHelpersTest` to verify pass**

Run (in CI/workstation): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.TtsAudioHelpersTest" --no-daemon`
Expected: PASS.

- [ ] **Step 6: Commit Task 1**

```bash
git add .gitignore android/app/libs/.gitkeep android/app/build.gradle.kts android/app/proguard-rules.pro .github/workflows/android-apk.yml android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsEngineMode.kt android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsProviderRegistry.kt android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt
git commit -m "build(tts): add sherpa-onnx v1.12.20 AAR setup and LOCAL_PIPER engine mode"
```

---

### Task 2: `LocalPiperModelStore` — Safe ZIP Extraction, Asset Validation, Atomic Swap, & Prefs

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/LocalPiperModelStore.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/LocalPiperModelStoreTest.kt`

**Interfaces:**
- Produces:
  - `data class LocalPiperModelStatus(val isInstalled: Boolean = false, val modelDirPath: String? = null, val modelFileSizeBytes: Long = 0L) { val displayLabel: String }`
  - `interface LocalPiperPrefs { fun getBoolean(key: String, defaultValue: Boolean): Boolean; fun getString(key: String): String?; fun saveInstalled(modelDirPath: String); fun clear() }`
  - `object LocalPiperZipExtractor` (`const val MODEL_FILENAME = "rem_id.onnx"`, `const val TOKENS_FILENAME = "tokens.txt"`, `const val ESPEAK_DIRNAME = "espeak-ng-data"`):
    - `fun isValidModelDir(dir: File): Boolean`
    - `fun extractAndInstall(zipStream: InputStream, modelsRootDir: File, targetDir: File, prefs: LocalPiperPrefs, onBeforeReplace: () -> Unit = {}): Result<LocalPiperModelStatus>`
    - `fun readStatus(targetDir: File, prefs: LocalPiperPrefs): LocalPiperModelStatus`
    - `fun deleteModel(targetDir: File, prefs: LocalPiperPrefs, onBeforeDelete: () -> Unit = {})`
  - `class LocalPiperModelStore(context: Context)`:
    - `val modelDir: File` (`File(context.filesDir, "tts_models/rem_id")`)
    - `fun readStatus(): LocalPiperModelStatus`
    - `suspend fun importFromUri(uri: Uri, onBeforeReplace: suspend () -> Unit = {}): Result<LocalPiperModelStatus>` (runs on `Dispatchers.IO`)
    - `suspend fun deleteModel(onBeforeDelete: suspend () -> Unit = {})` (runs on `Dispatchers.IO`)

- [ ] **Step 1: Write failing tests in `LocalPiperModelStoreTest.kt`**

Cover all 5 edge cases using JUnit `@Rule TemporaryFolder` and in-memory `FakeLocalPiperPrefs`:
1. `validFlatZipInstallsAndPersistsStatus`: ZIP containing `rem_id.onnx`, `tokens.txt`, and `espeak-ng-data/phontab` installs into `tts_models/rem_id`, sets `prefs` installed + `targetDir.absolutePath`, returns `"Aktif: rem_id.onnx"`.
2. `validSingleWrapperFolderZipUnwrapsAndInstalls`: ZIP containing `rem_piper_android_pack/rem_id.onnx`, `rem_piper_android_pack/tokens.txt`, `rem_piper_android_pack/espeak-ng-data/phontab` unwraps cleanly into `tts_models/rem_id`.
3. `zipSlipAttackIsRejectedWithoutWritingOutside`: ZIP containing `../../evil.txt` fails with `Result.isFailure`, cleans up staging folder, does not create `evil.txt`.
4. `incompleteZipFailsValidationAndPreservesExistingModel`: pre-install valid model, then import ZIP missing `espeak-ng-data` (or missing `tokens.txt`, or empty `espeak-ng-data/`), assert failure with clear missing-file message, zero leftover `.staging_*` dirs, and original `rem_id.onnx` content preserved intact.
5. `stalePrefsSelfHealWhenFilesDeletedAndDeleteModelCleansUp`: delete `rem_id.onnx` on disk while prefs say installed -> `readStatus()` returns `isInstalled = false` (`"Belum terpasang"`) and clears prefs; `deleteModel()` removes `tts_models/rem_id` and clears prefs.

- [ ] **Step 2: Run `LocalPiperModelStoreTest` to verify failure**

Run (in CI/workstation): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.LocalPiperModelStoreTest" --no-daemon`
Expected: FAIL (unresolved `LocalPiperZipExtractor`, `LocalPiperPrefs`, `LocalPiperModelStatus`).

- [ ] **Step 3: Implement `LocalPiperModelStore.kt`**

Implement `LocalPiperModelStatus`, `LocalPiperPrefs`, `LocalPiperZipExtractor` (using `ZipInputStream`, `canonicalPath.startsWith(canonicalStaging + File.separator)` Zip Slip guard, ignoring `__MACOSX/` and `._*`, unwrapping single wrapper dir if needed, validating `rem_id.onnx` > 0 bytes, `tokens.txt` > 0 bytes, `espeak-ng-data` dir with >= 1 nested file, atomic move/copy swap after `onBeforeReplace()`, persisting `local_piper_installed` & `local_piper_model_dir` in `asisten_prefs`), and `LocalPiperModelStore` wrapping Android `Context` + `ContentResolver` on `Dispatchers.IO`.

- [ ] **Step 4: Run `LocalPiperModelStoreTest` to verify pass**

Run (in CI/workstation): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.LocalPiperModelStoreTest" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit Task 2**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/audio/LocalPiperModelStore.kt android/app/src/test/java/com/ecosystemku/assistant/data/audio/LocalPiperModelStoreTest.kt
git commit -m "feat(tts): add LocalPiperModelStore with Zip Slip guard and atomic validation"
```

---

### Task 3: `LocalPiperTtsEngine`, `normalizeAudio` Anti-Clipping, & RMS Lip-Sync Helpers

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/LocalPiperTtsEngine.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/LocalPiperAudioHelpersTest.kt`

**Interfaces:**
- Consumes: `LocalPiperZipExtractor.MODEL_FILENAME`, `TOKENS_FILENAME`, `ESPEAK_DIRNAME`; `com.k2fsa.sherpa.onnx.{OfflineTts, OfflineTtsConfig, OfflineTtsModelConfig, OfflineTtsVitsModelConfig}`.
- Produces:
  - `data class LocalPiperAudio(val samples: FloatArray, val sampleRate: Int)`
  - `object LocalPiperAudioHelpers`:
    - `fun normalizeAudio(samples: FloatArray, targetPeak: Float = 0.94f): FloatArray`
    - `fun resolveNumThreads(availableProcessors: Int): Int` (clamped `2..4`)
    - `fun computeSliceMouthLevel(samples: FloatArray, offset: Int, count: Int, prevSmoothed: Double): Pair<Float, Double>` (returns `mouthLevel in 0f..1f` to `nextSmoothed`)
  - `class LocalPiperTtsEngine`:
    - `suspend fun ensureInitialized(modelDir: File): Result<Unit>`
    - `suspend fun synthesize(cleanText: String, modelDir: File): Result<LocalPiperAudio>`
    - `suspend fun unload()`

- [ ] **Step 1: Write failing tests in `LocalPiperAudioHelpersTest.kt`**

Assert:
1. `normalizeAudioScalesPeakToTargetAndNeverExceeds095`: for `floatArrayOf(0.5f, -1.6f, 0.2f)`, peak becomes `0.94f` (`abs <= 0.95f`), preserving sign & ratio.
2. `normalizeAudioHandlesEmptyAndSilentArraysWithoutAmplifyingNoise`: `FloatArray(0)` returns empty; `floatArrayOf(0f, 1e-6f, -5e-7f)` returns identical values without amplifying to `0.94f`.
3. `resolveNumThreadsClampsBetweenTwoAndFour`: `1 -> 2`, `2 -> 2`, `4 -> 4`, `8 -> 4`.
4. `computeSliceMouthLevelProducesZeroForSilenceAndBoundedEnvelopeForSpeech`: silence yields `0f`; `0.4f` sine/constant slice yields level in `0.4f..1.0f`.

- [ ] **Step 2: Run `LocalPiperAudioHelpersTest` to verify failure**

Run (in CI/workstation): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.LocalPiperAudioHelpersTest" --no-daemon`
Expected: FAIL (unresolved `LocalPiperAudioHelpers`).

- [ ] **Step 3: Implement `LocalPiperTtsEngine.kt`**

- Implement `LocalPiperAudio`, `LocalPiperAudioHelpers` (`normalizeAudio` with `maxAmp < 1e-4f` silence guard, `resolveNumThreads`, `computeSliceMouthLevel` using `-40 dB .. -14 dB` logarithmic RMS matching `TtsAudioManager.rmsSink`).
- Implement `LocalPiperTtsEngine` with `Mutex`, `withContext(Dispatchers.IO)` initialization of `OfflineTts` (`noiseScale = 0.45f`, `lengthScale = 1.0f`, `noiseScaleW = 0.6f`, `provider = "cpu"`, `debug = false`), `tts.generate(text = cleanText, sid = 0, speed = 1.0f)`, `normalizeAudio(...)`, and `unload()` calling `free()`.

- [ ] **Step 4: Run `LocalPiperAudioHelpersTest` to verify pass**

Run (in CI/workstation): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.LocalPiperAudioHelpersTest" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit Task 3**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/audio/LocalPiperTtsEngine.kt android/app/src/test/java/com/ecosystemku/assistant/data/audio/LocalPiperAudioHelpersTest.kt
git commit -m "feat(tts): add LocalPiperTtsEngine with V2 config and normalizeAudio safeguard"
```

---

### Task 4: `TtsAudioManager` AudioTrack Streaming, `AUTO` Runtime Failover, & `RemChatOrchestrator`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt`

**Interfaces:**
- Consumes: `LocalPiperModelStore`, `LocalPiperTtsEngine`, `LocalPiperAudioHelpers`, `TtsEngineMode.LOCAL_PIPER`.
- Produces on `TtsAudioManager`:
  - `fun getLocalPiperStatus(): LocalPiperModelStatus`
  - `fun isLocalPiperPrimary(): Boolean`
  - `fun isSpeechTtsReady(): Boolean`
  - `fun prewarmLocalPiperIfReady()`
  - `suspend fun importLocalPiperModel(uri: Uri): Result<LocalPiperModelStatus>`
  - `suspend fun deleteLocalPiperModel(): LocalPiperModelStatus`
  - `suspend fun playLocalPiperTestSample(profileName: String = ""): Result<Unit>`
  - `fun playTts(text: String, targetLanguage: String = "", needsTranslation: Boolean = false, fallbackClip: String? = null, fallbackIndonesianText: String = text)`
  - Pure companion helpers for unit tests: `shouldUseLocalPiperPrimary(mode: TtsEngineMode, hasCloudCandidates: Boolean, isLocalInstalled: Boolean): Boolean`, `shouldPrewarmLocalPiper(mode: TtsEngineMode, isLocalInstalled: Boolean): Boolean`.

- [ ] **Step 1: Add unit tests for `shouldUseLocalPiperPrimary`, `shouldPrewarmLocalPiper`, and `getCallEngineLabel` logic in `TtsAudioHelpersTest.kt`**

Assert:
- `LOCAL_PIPER` + installed -> primary `true`, prewarm `true`.
- `AUTO` + no Cloud + installed -> primary `true`, prewarm `true`.
- `AUTO` + Cloud configured + installed -> primary `false`, prewarm `true` (ready for runtime failover).
- `ELEVENLABS` / `CLIPS_ONLY` -> primary `false`, prewarm `false`.

- [ ] **Step 2: Run `TtsAudioHelpersTest` to verify failure**

Run (in CI/workstation): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.TtsAudioHelpersTest" --no-daemon`
Expected: FAIL.

- [ ] **Step 3: Implement Local Piper `AudioTrack` playback and `AUTO` runtime failover in `TtsAudioManager.kt`**

- Instantiate `localPiperStore = LocalPiperModelStore(appContext)` and `localPiperEngine = LocalPiperTtsEngine()`.
- Maintain `activeAudioTrack: AudioTrack?` and `localStreamChannel: Channel<String>?` / `localStreamJob: Job?` (or unified `callStreamJob` handling Cloud-to-Piper failover before `anyAudioQueued`).
- Implement `playPcmFloatBlocking(gen: Int, samples: FloatArray, sampleRate: Int, inCall: Boolean)` on `Dispatchers.IO`:
  - Build `AudioTrack` (`ENCODING_PCM_FLOAT`, `CHANNEL_OUT_MONO`, `sampleRate`, `AudioTrack.MODE_STREAM`) with `AudioAttributes` reading `callAudioRouter.requiresCommunicationUsage.value`.
  - Write 512-float slices while `gen == playbackGen.get()` and `isActive`; update `_isSpeaking`, `_isCallAudioBusy`, and `_mouthLevel` via `LocalPiperAudioHelpers.computeSliceMouthLevel`.
  - Stop/release `AudioTrack` in `finally` and reset `_mouthLevel` / `_isSpeaking` when queue finishes.
- Update `playTts(...)` and `startSpeechStream(...)`:
  - If `isLocalPiperPrimary()` -> synthesize via `IndonesianTtsNormalizer.normalize(...)` -> `localPiperEngine.synthesize(...)` -> `playPcmFloatBlocking(...)`.
  - If `engineMode == TtsEngineMode.AUTO` and Cloud fails before `anyAudioQueued` and `localPiperStore.readStatus().isInstalled`:
    - In `playTts`: seamlessly synthesize `fallbackIndonesianText` via `LocalPiperTtsEngine` + `AudioTrack` and suppress Cloud error banner (only report error if Piper also fails).
    - In `startSpeechStream`: switch `streamSwitchedToLocalPiper = true`, synthesize accumulated Indonesian text + remaining sentences from `channel` via `LocalPiperTtsEngine` + `AudioTrack`, and suppress Cloud error banner unless Piper also fails.
- Update `stopTtsImmediateInternal()` and `release()` to stop `activeAudioTrack` immediately and `localPiperEngine.unload()` on release.
- Update `getActiveLanguageCode()` and `getCallEngineLabel()` (`"Lokal · Piper"` when `isLocalPiperPrimary()`).

- [ ] **Step 4: Update `RemChatOrchestrator.kt`**

- Replace `val hasCloudTts = activeTts != null` readiness gate with `val hasSpeechTts = audioManager.isSpeechTtsReady()` (keeping `activeTts` for language when Cloud is primary, and `audioManager.getActiveLanguageCode()`).
- Pass `fallbackIndonesianText = finalSpeechStreamable` in both `playTts(...)` call sites (lines ~766 and ~798).

- [ ] **Step 5: Run `TtsAudioHelpersTest` to verify pass**

Run (in CI/workstation): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.TtsAudioHelpersTest" --no-daemon`
Expected: PASS.

- [ ] **Step 6: Commit Task 4**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt
git commit -m "feat(tts): integrate AudioTrack PCM playback and AUTO runtime failover to Local Piper"
```

---

### Task 5: Setelan UI, ViewModels (`AsistenViewModel`, `AssistOverlayViewModel`), `MainActivity`, & Docs Sync

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/assist/AssistOverlayViewModel.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`
- Modify: `README.md`
- Modify: `android/README.md`

**Interfaces:**
- Consumes: `TtsAudioManager.{getLocalPiperStatus, importLocalPiperModel, deleteLocalPiperModel, playLocalPiperTestSample, prewarmLocalPiperIfReady, getCallEngineLabel}`.
- Produces on `AsistenUiState` & `AsistenViewModel`:
  - `val localPiperStatus: LocalPiperModelStatus = LocalPiperModelStatus()`
  - `val isImportingLocalPiper: Boolean = false`
  - `val localPiperError: String? = null`
  - `fun importLocalPiperModel(uri: Uri)`
  - `fun deleteLocalPiperModel()`
  - `fun testLocalPiperVoice()`
- Produces on `SetelanScreen`:
  - Parameters `localPiperStatus`, `isImportingLocalPiper`, `localPiperError`, `onImportLocalPiperZip: (Uri) -> Unit`, `onDeleteLocalPiperModel: () -> Unit`, `onTestLocalPiperVoice: () -> Unit`.

- [ ] **Step 1: Wire Local Piper state, pre-warm, import, delete, and test in `AsistenViewModel.kt` and `AssistOverlayViewModel.kt`**

- In `AsistenViewModel.refreshAsistenPrefsIntoState()`: read `audioManager.getLocalPiperStatus()`, call `audioManager.prewarmLocalPiperIfReady()`, update `localPiperStatus` and `callEngineLabel`.
- In `AsistenViewModel.setTtsEngineMode(mode)`: call `audioManager.prewarmLocalPiperIfReady()`, refresh `callEngineLabel`.
- Implement `importLocalPiperModel(uri: Uri)`, `deleteLocalPiperModel()`, and `testLocalPiperVoice()` in `AsistenViewModel` (updating `isImportingLocalPiper`, `localPiperError`, `localPiperStatus`, `callEngineLabel`, `ttsStatusOk`, `ttsStatusMessage`, and `showBannerMessage`).
- In `AssistOverlayViewModel.reloadPrefs()`: call `audioManager.prewarmLocalPiperIfReady()`.

- [ ] **Step 2: Add "Model Suara Lokal (Offline Piper)" card to `SetelanScreen.kt` & connect in `MainActivity.kt`**

- Add `rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument())` launched with `arrayOf("application/zip", "application/x-zip-compressed", "*/*")` calling `onImportLocalPiperZip(uri)`.
- Add the **Model Suara Lokal (Offline Piper)** card inside the TTS section in `AI_SUARA`:
  - Show status badge (*"Aktif: rem_id.onnx"* / *"Belum terpasang"*) + model size/path when installed.
  - Show `LinearProgressIndicator` + status label while `isImportingLocalPiper` is true.
  - Show `localPiperError` in `SemanticDanger` when non-null.
  - Provide **Impor Paket Model (.zip)** button, **Test Suara** button (when installed), and **Hapus Model** button (when installed, triggering a `RemAlertDialog` confirmation before calling `onDeleteLocalPiperModel()`).
  - When `ttsEngineMode == TtsEngineMode.LOCAL_PIPER`, show concise info pointing to the Local Piper card below instead of Cloud credentials card.
- Pass the new state & callbacks from `MainActivity.kt` into `SetelanScreen(...)`.

- [ ] **Step 3: Sync `README.md` and `android/README.md`**

Document `LOCAL_PIPER` (`sherpa-onnx` `v1.12.20` AAR auto-fetch), runtime `rem_piper_android_pack.zip` import (`tts_models/rem_id`), calibrated V2 inference + `normalizeAudio` anti-clipping, `AudioTrack` + Live2D lip-sync, and `AUTO` runtime failover.

- [ ] **Step 4: Run full unit test suite & Debug APK build**

Run (in CI/workstation with JDK 17 + Android SDK):
`gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon --stacktrace`
Expected: All tests PASS and `app-debug.apk` builds cleanly with `sherpa-onnx-static-link-onnxruntime-1.12.20.aar` fetched into `android/app/libs/`.

- [ ] **Step 5: Commit Task 5**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt android/app/src/main/java/com/ecosystemku/assistant/ui/assist/AssistOverlayViewModel.kt android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt README.md android/README.md
git commit -m "feat(tts): add Local Piper model management UI in Setelan and sync docs"
```
