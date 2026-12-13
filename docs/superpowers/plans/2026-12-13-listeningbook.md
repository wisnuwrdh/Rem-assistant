# `@listeningbook` Implementation Plan

> **For agentic workers:** Execute inline task-by-task via `superpowers:executing-plans` (no subagents). Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Enable zero-cost offline listening of `.pdf` and `.md` (plus `.txt`/`.json`) documents in Asisten via `@listeningbook` or `"Dengarkan"`, rendered in a full-screen Spotify-style player backed by a generic `MediaSessionService` for background & lock-screen playback.

**Architecture:** Extend `ChatAttachmentStorage` and `ChatDocumentProcessor` with offline `pdfbox-android` text extraction (storing extracted UTF-8 text only, never duplicate binary PDFs). Build a pure-JVM `DocumentSpeechPlanner` + `BookBookmarkStore`, connect `LocalPiperTtsEngine` (with `speed`) through a `SimpleBasePlayer` (`DocumentBookPlayer`) hosted inside `RemMediaPlaybackService` (`MediaSessionService`) around a generic `PlaybackSource` contract, and wire `@listeningbook` + `ListeningPlayerSheet` into `AsistenViewModel`/`AsistenScreen` bypassing all LLM gates.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, AndroidX Media3 (`media3-exoplayer`, `media3-common`, `media3-session` 1.4.1), `com.tom-roush:pdfbox-android` (`2.0.27.0`), `sherpa-onnx` `1.12.20` (`OfflineTts`), JUnit4.

**Spec:** [`docs/superpowers/specs/2026-12-13-listeningbook-design.md`](../specs/2026-12-13-listeningbook-design.md)

## Global Constraints
- `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`; no Room schema migration.
- Zero new modules in `AppsHubScreen` / `BottomNavBar`; everything stays in Asisten + shared `data/audio` and `data/local`.
- Strictly zero-cost & no-LLM: `@listeningbook` and `"Dengarkan"` never require `ApiKeyStore.isLlmConfigured(...)` and never call Cloud TTS (`ElevenLabs` / `Fish Audio`).
- Never store duplicate raw `.pdf` binaries in `filesDir/chat_attachments/`; store extracted UTF-8 text only (`MAX_PDF_INPUT_BYTES = 25 MB`, `MAX_EXTRACTED_TEXT_BYTES = 5 MB`).
- Audio output badge is read-only (`AudioManager.getDevices(GET_DEVICES_OUTPUTS)`); tapping opens Android system volume/sound settings (no `MODE_IN_COMMUNICATION` or `BLUETOOTH_CONNECT`).
- `RemAssistOverlayActivity` only updates its attachment menu label (`"Dokumen (.pdf / .md / .txt / .json)"`); `@listeningbook` & player UI stay in `AsistenScreen` for v1.

## Review Focus
- Image-only scanned PDF yields 0 extractable characters → rejects cleanly with `"PDF tidak memiliki teks yang dapat dibaca (kemungkinan hasil scan gambar)."` without saving a blank file.
- Local Piper model not installed → shows prompt with shortcut to Settings → AI & Suara (`LocalPiperCard`) instead of failing silently or demanding LLM config.
- User switches tab, minimizes app, or locks screen while listening → `setForegroundActive(false)` / `setAsistenTabActive(false)` does not stop `RemMediaPlaybackService`.
- Bluetooth headset disconnects or audio focus is lost → auto-pauses playback, persists bookmark, and updates `MediaSession` state.
- User deletes document from player menu or deletes chat session → stops active playback if matching, deletes file from `ChatAttachmentStorage`, and removes entry from `BookBookmarkStore`.

---

## File Structure

- **Modify:** `android/gradle/libs.versions.toml`, `android/app/build.gradle.kts`, `android/app/src/main/AndroidManifest.xml`
- **Create:** `android/app/src/main/java/com/ecosystemku/assistant/data/local/PdfTextExtractor.kt`
- **Modify:** `android/app/src/main/java/com/ecosystemku/assistant/data/local/ChatDocumentProcessor.kt`, `ChatAttachmentStorage.kt`
- **Create:** `android/app/src/main/java/com/ecosystemku/assistant/data/audio/DocumentSpeechPlanner.kt`, `BookBookmarkStore.kt`
- **Modify:** `android/app/src/main/java/com/ecosystemku/assistant/data/audio/LocalPiperTtsEngine.kt`, `TtsAudioManager.kt`
- **Create:** `android/app/src/main/java/com/ecosystemku/assistant/data/audio/PlaybackSource.kt`, `DocumentBookPlayer.kt`, `RemMediaPlaybackService.kt`, `RemMediaControllerHost.kt`
- **Create:** `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/ListeningPlayerSheet.kt`, `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/ListeningCommandHelper.kt`
- **Modify:** `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`, `AsistenScreen.kt`, `MainActivity.kt`, `RemAssistOverlayActivity.kt`
- **Tests (Create/Modify):** `ChatDocumentProcessorTest.kt`, `DocumentSpeechPlannerTest.kt`, `BookBookmarkStoreTest.kt`, `DocumentBookPlayerHelpersTest.kt`, `ListeningCommandHelperTest.kt`
- **Docs:** `README.md`, `android/README.md`

---

### Task 1: Dependencies, PDF/TXT Support & Text Extraction

**Files:**
- Modify: `android/gradle/libs.versions.toml`, `android/app/build.gradle.kts`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/local/PdfTextExtractor.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/ChatDocumentProcessor.kt:45-175`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/ChatAttachmentStorage.kt:30-165`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/local/ChatDocumentProcessorTest.kt`

**Interfaces:**
- Produces: `PdfTextExtractor.formatExtractedPages(pages: List<Pair<Int, String>>): String`, `ChatDocumentProcessor.documentExtension(filename)` returning `"pdf" | "txt" | "md" | "json" | ""`, `ChatAttachmentStorage.saveDocumentFromUri(...)` supporting `.pdf` & `.txt`.

- [ ] **Step 1: Write failing tests in `ChatDocumentProcessorTest.kt`**
  - `testPdfAndTxtExtensionsAndMimeRecognition`: asserts `.pdf`/`.txt` recognized by `isDocumentAttachment`, `documentExtension`, and `normalizeExtensionFromNameOrMime`.
  - `testFormatExtractedPagesRejectsBlankAndChunksMarkdown`: asserts `PdfTextExtractor.formatExtractedPages` formats `## Halaman 1` headers, skips blank pages, and `ChatDocumentProcessor.prepareDocument("doc_1_ab__book.pdf", text, 100L)` produces non-empty `DocumentChunk` list.
- [ ] **Step 2: Run test to verify failure**
  - Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.local.ChatDocumentProcessorTest" --no-daemon`
  - Expected: FAIL (`PdfTextExtractor` unresolved / `.pdf` returns `""`).
- [ ] **Step 3: Add dependencies & implement PDF/TXT extraction**
  - In `libs.versions.toml` & `app/build.gradle.kts`: add `androidx-media3-session` (`media3 = "1.4.1"`) and `pdfbox-android` (`2.0.27.0`); exclude `META-INF/DEPENDENCIES` (already excluded) and any conflicting `META-INF/*.kotlin_module` if needed.
  - Create `PdfTextExtractor`: `extractText(context: Context, inputStream: InputStream): Result<String>` using `PDFBoxResourceLoader.init(context.applicationContext)`, `PDDocument.load(inputStream)`, page-by-page `PDFTextStripper`, and pure helper `formatExtractedPages(pages)`. Return failure `"PDF tidak memiliki teks yang dapat dibaca (kemungkinan hasil scan gambar)."` if all pages are blank.
  - Update `ChatDocumentProcessor` & `ChatAttachmentStorage`: support `"pdf"` and `"txt"` in extension/MIME maps (`SUPPORTED_DOCUMENT_MIME_TYPES` adds `"application/pdf"`), stream up to `MAX_PDF_INPUT_BYTES = 25L * 1024L * 1024L` for PDF, cap extracted UTF-8 text at `MAX_DOCUMENT_BYTES` (5 MB), and write extracted UTF-8 text directly to `doc_<ts>_<hex8>__<name>.pdf` (no binary PDF copy).
- [ ] **Step 4: Run tests to verify pass**
  - Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.local.ChatDocumentProcessorTest" --no-daemon`
  - Expected: PASS.
- [ ] **Step 5: Commit**
  - `git add android/gradle/libs.versions.toml android/app/build.gradle.kts android/app/src/main/java/com/ecosystemku/assistant/data/local/ android/app/src/test/java/com/ecosystemku/assistant/data/local/ChatDocumentProcessorTest.kt`
  - `git commit -m "feat(docs): support offline PDF and TXT extraction without storing raw PDFs"`

---

### Task 2: Speech Planner, Bookmark Store & Piper Speed Support

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/DocumentSpeechPlanner.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/BookBookmarkStore.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/LocalPiperTtsEngine.kt:140-210`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/DocumentSpeechPlannerTest.kt`, `BookBookmarkStoreTest.kt`

**Interfaces:**
- Produces: `PlannedSection(chunkIndex: Int, title: String, sentences: List<String>, totalChars: Int)`, `DocumentSpeechPlanner.plan(chunks: List<DocumentChunk>): List<PlannedSection>`, `DocumentSpeechPlanner.estimateRemainingMs(sections: List<PlannedSection>, chunkIndex: Int, sentenceIndex: Int, speed: Float): Long`, `BookBookmarkStore` (`save`, `load`, `remove`, `pruneMissing`), `LocalPiperTtsEngine.synthesize(cleanText: String, modelDir: File, speed: Float = 1.0f)`.

- [ ] **Step 1: Write failing tests in `DocumentSpeechPlannerTest.kt` and `BookBookmarkStoreTest.kt`**
  - `testSplitsLongChunkIntoBoundedSpeakableSentences`: asserts markdown stripped, sentences capped at `<= 250` chars, empty/decorative lines dropped.
  - `testEstimateRemainingMsScalesWithSpeed`: asserts `1.5f` speed produces shorter remaining time than `1.0f` and reaches `0L` past end.
  - `testBookmarkCodecAndPruneMissing`: asserts JSON round-trip of `(chunkIndex, sentenceIndex, playbackSpeed)` and removal of orphaned filenames.
- [ ] **Step 2: Run tests to verify failure**
  - Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.DocumentSpeechPlannerTest" --tests "com.ecosystemku.assistant.data.audio.BookBookmarkStoreTest" --no-daemon`
  - Expected: FAIL (`Unresolved reference`).
- [ ] **Step 3: Implement `DocumentSpeechPlanner`, `BookBookmarkStore`, and `LocalPiperTtsEngine` speed**
  - `DocumentSpeechPlanner`: uses `IndonesianTtsNormalizer.stripMarkdown(...)`, splits on sentence punctuation/newlines into `<= 240` char segments, estimates duration using `~14` chars/sec at `1.0f` divided by `speed`.
  - `BookBookmarkStore`: stores JSON per `storageFilename` under `"listeningbook_bookmark_<key>"` in `SharedPreferences` (`asisten_prefs`) plus index key for `pruneMissing(existingFilenames)`.
  - `LocalPiperTtsEngine`: add `speed: Float = 1.0f` to `synthesize` & `generateWithWatchdog`, clamped to `0.5f..2.0f`, passed to `tts.generate(text = text, sid = 0, speed = safeSpeed)`.
- [ ] **Step 4: Run tests to verify pass**
  - Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.*" --no-daemon`
  - Expected: PASS.
- [ ] **Step 5: Commit**
  - `git add android/app/src/main/java/com/ecosystemku/assistant/data/audio/DocumentSpeechPlanner.kt android/app/src/main/java/com/ecosystemku/assistant/data/audio/BookBookmarkStore.kt android/app/src/main/java/com/ecosystemku/assistant/data/audio/LocalPiperTtsEngine.kt android/app/src/test/java/com/ecosystemku/assistant/data/audio/`
  - `git commit -m "feat(audio): add document speech planner, bookmark store, and Piper speed control"`

---

### Task 3: Generic `PlaybackSource`, `DocumentBookPlayer` & `RemMediaPlaybackService`

**Files:**
- Modify: `android/app/src/main/AndroidManifest.xml`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt` (add coordination callback/stop hook when book playback starts or chat TTS starts)
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/PlaybackSource.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/DocumentBookPlayer.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/RemMediaPlaybackService.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/RemMediaControllerHost.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/DocumentBookPlayerHelpersTest.kt`

**Interfaces:**
- Produces: `PlaybackSource.Document(...)`, `ListeningPlayerState`, `SleepTimerPreset`, `RemMediaControllerHost` (`state: StateFlow<ListeningPlayerState>`, `playDocument(...)`, `togglePlayPause()`, `nextSection()`, `previousSection()`, `stepSentence(delta: Int)`, `seekToSection(index: Int)`, `seekToSentence(index: Int)`, `setSpeed(speed: Float)`, `setSleepTimer(preset: SleepTimerPreset)`, `stopAndClear()`).

- [ ] **Step 1: Write failing unit tests in `DocumentBookPlayerHelpersTest.kt`**
  - `testPreviousSectionRestartsWhenPastSentenceTwoAndGoesPrevAtStart`: asserts `resolvePreviousTarget(chunkIdx=2, sentenceIdx=3)` returns `(2, 0)` and `(2, 1)` returns `(1, 0)`.
  - `testSleepTimerCountdownAndEndOfSectionStop`: asserts fixed-minute timer counts down and `"end_of_section"` marks pause on section boundary.
- [ ] **Step 2: Run test to verify failure**
  - Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.DocumentBookPlayerHelpersTest" --no-daemon`
  - Expected: FAIL.
- [ ] **Step 3: Implement Manifest permissions/service, `PlaybackSource`, `DocumentBookPlayer`, `RemMediaPlaybackService`, and `RemMediaControllerHost`**
  - `AndroidManifest.xml`: add `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK`; register `RemMediaPlaybackService` with `android:foregroundServiceType="mediaPlayback"` and `androidx.media3.session.MediaSessionService` intent filter.
  - `DocumentBookPlayer` (`SimpleBasePlayer` on main looper): maps `PlannedSection`s to `MediaItem`s with `MediaMetadata` (`title`, `albumTitle`, `artist = "Rem Reader"`, `artworkData`), synthesizes via shared `LocalPiperTtsEngine` (or singleton accessor via `EcosystemKuApp`/service) with 1-sentence lookahead channel on `Dispatchers.IO`, plays via `AudioTrack` (`USAGE_MEDIA`, `CONTENT_TYPE_SPEECH`), handles `AudioManager` focus + `ACTION_AUDIO_BECOMING_NOISY` auto-pause, updates `BookBookmarkStore`, and supports sleep timer + `setPlaybackParameters`.
  - `RemMediaPlaybackService` (`MediaSessionService`): owns `MediaSession` (tapping notification opens `MainActivity` with `EXTRA_OPEN_LISTENING_PLAYER = true`), creates `rem_media_playback` notification channel, and routes `PlaybackSource.Document` to `DocumentBookPlayer` (leaving `ExoPlayer` slot cleanly swappable for future `AudioFile`).
  - `RemMediaControllerHost`: binds `MediaController` to `RemMediaPlaybackService`, coordinates stop/pause with `TtsAudioManager` so native Piper never contends, and resolves active read-only audio output label via `AudioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)`.
- [ ] **Step 4: Run tests to verify pass**
  - Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.audio.DocumentBookPlayerHelpersTest" --no-daemon`
  - Expected: PASS.
- [ ] **Step 5: Commit**
  - `git add android/app/src/main/AndroidManifest.xml android/app/src/main/java/com/ecosystemku/assistant/data/audio/ android/app/src/test/java/com/ecosystemku/assistant/data/audio/DocumentBookPlayerHelpersTest.kt`
  - `git commit -m "feat(media): add generic MediaSessionService and offline Piper DocumentBookPlayer"`

---

### Task 4: `@listeningbook` Command, Lifecycle Exceptions & `ListeningPlayerSheet` UI

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/ListeningCommandHelper.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/ListeningPlayerSheet.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/assist/RemAssistOverlayActivity.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/ListeningCommandHelperTest.kt`

**Interfaces:**
- Produces: `ListeningCommandHelper.isListeningBookCommand(text: String): Boolean`, `ListeningCommandHelper.shouldShowMentionSuggestion(input: String): Boolean`, `AsistenViewModel.startListeningBook(filename: String)`, `AsistenViewModel.openListeningPlayer()`, `ListeningPlayerSheet(...)`.

- [ ] **Step 1: Write failing tests in `ListeningCommandHelperTest.kt`**
  - `testDetectsListeningBookCommandAndAutocompletePrefix`: asserts `"@listeningbook"`, `"@listeningbook baca ini"` return `true`; `"@list"` shows mention suggestion; `"halo @"` shows suggestion; normal text returns `false`.
- [ ] **Step 2: Run test to verify failure**
  - Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.domain.asisten.ListeningCommandHelperTest" --no-daemon`
  - Expected: FAIL.
- [ ] **Step 3: Implement command helper, ViewModel hooks, player UI & overlay menu label**
  - `AsistenViewModel`:
    - Intercept `@listeningbook` in `sendMessage()` **before** `ApiKeyStore.isLlmConfigured(...)`.
    - Check `audioManager.getLocalPiperStatus().isInstalled`; if false, show prompt/banner with `"Buka Setelan Suara"` action.
    - If pending doc attached -> save user chat bubble (without LLM reply) + start playback + open `ListeningPlayerSheet`; if no pending doc -> use latest session doc (or trigger picker if session has none / quick chooser if >1).
    - In `setForegroundActive(false)` and `setAsistenTabActive(false)`: do **not** stop `RemMediaControllerHost` when listening playback is active.
    - In `deleteSession` / `deleteAll` / player `"Hapus dokumen"` action: stop playback if matching file, delete file via `ChatAttachmentStorage`, and remove bookmark via `BookBookmarkStore`.
  - `AsistenScreen` + `ListeningPlayerSheet`:
    - Update `+` menu label to `"Dokumen (.pdf / .md / .txt / .json)"`; add `@listeningbook` autocomplete chip above input capsule; add `"Dengarkan"` button on `ChatDocumentCard` and `DocumentPreviewDialog`; add compact Now-Listening mini-bar when minimized; build `ListeningPlayerSheet` (full-screen overlay with cover/waveform, section title, progress slider, Play/Pause, Prev/Next, `-1/+1` sentence steppers, speed toggle, sleep timer picker, read-only audio output badge opening system `Settings.Panel.ACTION_VOLUME` / `ACTION_SOUND_SETTINGS`, section outline drawer, overflow `"Lihat teks bagian ini"` & `"Hapus dokumen"`).
  - `MainActivity`: handle `EXTRA_OPEN_LISTENING_PLAYER` intent extra to open `ListeningPlayerSheet`.
  - `RemAssistOverlayActivity`: update attachment menu label to `"Dokumen (.pdf / .md / .txt / .json)"`.
- [ ] **Step 4: Run full JVM unit test suite & assembleDebug**
  - Run: `gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon --stacktrace`
  - Expected: All unit tests PASS and debug APK compiles cleanly.
- [ ] **Step 5: Commit**
  - `git add android/app/src/`
  - `git commit -m "feat(asisten): add @listeningbook command, full-screen player, and background playback"`

---

### Task 5: Documentation Sync

**Files:**
- Modify: `README.md`, `android/README.md`

- [ ] **Step 1: Update `README.md` and `android/README.md`**
  - Document `@listeningbook` zero-cost offline reader, `.pdf` / `.txt` document ingestion, `RemMediaPlaybackService` (`MediaSessionService`), and `ListeningPlayerSheet` controls.
- [ ] **Step 2: Verify repo state and commit**
  - Run: `git status`
  - `git add README.md android/README.md`
  - `git commit -m "docs: document @listeningbook offline reader and background media service"`
