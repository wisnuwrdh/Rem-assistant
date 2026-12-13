# `@listeningbook` — Zero-Cost Offline Document Reader & Generic Background Media Player

**Date:** 2026-12-13  
**Size:** Project (no Room schema migration required)

## 1. Intent & Why

The user is an auditory learner who often prefers listening over reading long documents. They want Rem to read uploaded `.pdf` and `.md` documents aloud at **zero cost** (offline, without needing an LLM configured or paid Cloud TTS), triggered cleanly via a special `@listeningbook` command in chat, opening a focused Spotify-style player screen, and continuing playback in the background with Android lock-screen / notification media controls.

Crucially, the user explicitly does **not** want another sub-app module added to `AppsHubScreen`, and plans to reuse this same player + background media architecture later so Rem can also play music.

---

## 2. Goals, Non-Goals, and Anti-Goals

### Goals
- **Zero-cost & No-LLM Operation:** `@listeningbook` and "Dengarkan" document playback must work completely offline via Local Piper (`OfflineTts`), never requiring `ApiKeyStore.isLlmConfigured(...)` and never calling `RemChatOrchestrator` or paid Cloud TTS APIs.
- **Zero New Apps Hub Modules:** Everything lives inside the existing **Asisten** tab + shared `data/audio` and `data/local` layers.
- **PDF & Markdown Support:** Extract readable text offline from `.pdf` files and continue supporting `.md` (plus existing `.json` and lightweight `.txt`) without duplicating raw `.pdf` binaries on disk.
- **Focused Spotify-Style Player Overlay:** Full-screen player overlay (same presentation pattern as `RemCallScreen`) showing document title, active section/chapter, sentence/section progress bar + estimated time remaining, Play/Pause, Prev/Next navigation, playback speed (`0.8x`, `1.0x`, `1.2x`, `1.5x`), sleep timer, active audio output indicator badge (tapping opens system sound/output settings), section outline drawer, and a "Hapus dokumen" action.
- **Background & Lock-Screen Media Playback:** Keep playing when switching tabs, minimizing the app, or locking the screen via a `ForegroundService` (`mediaPlayback`) + `MediaSession` (`media3-session`) with standard lock-screen/notification Play/Pause/Prev/Next controls and headset/Bluetooth media button support.
- **Generic Media Architecture for Future Music:** Decouple `RemMediaPlaybackService` and the player UI around a generic `PlaybackSource` abstraction (`PlaybackSource.Document` now; `PlaybackSource.AudioFile` later) so adding music playback later requires no structural rewrite.
- **Bookmark Persistence & Clean Storage:** Remember last `(chunkIndex, sentenceIndex)` per document so interrupted listening resumes cleanly, and clean up extracted files + bookmarks when chat sessions or documents are deleted.

### Non-Goals
- **Music Playback Implementation (v1):** Browsing/playing `.mp3`/`.m4a`/streaming music tracks and `@playmusic` commands are **out of scope** for this spec; only the generic `MediaSession` + `PlaybackSource` + player UI foundation is built now.
- **OCR for Scanned Image PDFs:** Image-only PDFs without embedded text streams are rejected with a clear error message rather than bundling an OCR engine.
- **Cloud TTS Fallback for Books:** `@listeningbook` never falls back to ElevenLabs/Fish Audio so users cannot accidentally incur API charges when listening to long documents.
- **Pre-rendering Whole Chapters to WAV Disk Cache:** Audio is synthesized on-the-fly per sentence/utterance to keep start latency near-instant (~1s) and avoid bloated audio cache files.

### Anti-Goals
- Adding a new tab or sub-app tile to `AppsHubScreen` / `BottomNavBar`.
- Stopping book playback when the user switches away from the Asisten tab or locks the phone (unlike normal chat TTS).
- Storing duplicate raw `.pdf` files inside `filesDir/chat_attachments/`.

---

## 3. Constraints
- **Platform:** Android `minSdk = 26`, `targetSdk = 35` (`compileSdk = 35`), Jetpack Compose + Material 3, Media3 `1.4.1`, `sherpa-onnx` `1.12.20` (`OfflineTts`).
- **Concurrency:** `LocalPiperTtsEngine` serializes all native `OfflineTts.generate(...)` calls on a single dedicated executor with a watchdog timeout. Normal chat/call TTS and `@listeningbook` must share `LocalPiperTtsEngine` cleanly—starting book playback stops active chat TTS, and starting chat/call TTS or `stop()` stops or yields cleanly without concurrent native calls.
- **Storage Budget:** Keep extracted document text compact; never duplicate raw PDF binaries.
- **Documentation Sync:** Update `android/README.md` (or module READMEs if present) per workspace rules when interfaces/features are added.

---

## 4. Approaches Considered

1. **Approach 1: `@listeningbook` Chat Command + Full-Screen Player Overlay + Generic `MediaSessionService` *(Selected)***
   - Triggered via `@listeningbook` in chat (with `@` autocomplete chip) + attached/selected document, or via a **"Dengarkan"** button on any document card / `DocumentPreviewDialog`.
   - Opens a dedicated full-screen player sheet (`ListeningPlayerSheet`) over `AsistenScreen` and delegates synthesis + playback to `RemMediaPlaybackService` (`MediaSessionService` + `MediaSession`).
   - **Why selected:** Zero new modules, bypasses LLM checks, delivers the exact focused Spotify-style player + lock-screen media controls requested, and directly establishes the generic media service needed for future music commands.

2. **Approach 2: Audio Mini-Bar Inside `DocumentPreviewDialog` *(Rejected)***
   - Adds play/pause controls inside the existing text preview modal.
   - **Why rejected:** Does not provide the distraction-free full-screen audio player UX, lacks a clean path for lock-screen/music reuse, and keeps text reading front-and-center instead of auditory listening.

3. **Approach 3: New "Reader / Audiobook" Sub-App Module in `AppsHubScreen` *(Rejected)***
   - Dedicated tab/card in `AppsHubScreen`.
   - **Why rejected:** Violates the explicit constraint against adding more modules.

---

## 5. User Decisions & Author Calls

| Decision Area | Call Made | Source / Rationale |
|---|---|---|
| Entry & Architecture | Approach 1 (`@listeningbook` + Full-screen Player + `MediaSessionService`) | Selected by user to support future music playback |
| Supported Document Formats | `.pdf`, `.md`/`.markdown`, `.json` (existing), plus `.txt` | User primarily uploads `.pdf` and `.md`; `.txt` is trivial UTF-8 |
| PDF Extraction Library | `com.tom-roush:pdfbox-android` (offline `PDFTextStripper`) | `android.graphics.pdf.PdfRenderer` renders bitmaps only and cannot extract text |
| Storage & Cache Policy | Option A + explicit delete: store **extracted UTF-8 text only** in `filesDir/chat_attachments/`, auto-cleaned on session/history delete + **"Hapus dokumen"** button in player | Prevents binary PDF duplication; keeps storage tiny (~100–300 KB per book) while preserving chat history continuity (Author call after user delegated) |
| TTS Engine | Force `LocalPiperTtsEngine` directly (bypass Cloud TTS & LLM) | Guarantees strict zero-cost offline listening; prompts to install Piper model if missing |
| Progress & Seek Model | Sentence-level on-the-fly streaming within each `DocumentChunk`; seek/skip by sentence or section, with estimated remaining time | Instant playback start (~1s), zero temp WAV bloat, and supports exact sentence bookmarking (Author call) |
| Music Scope | Generic `PlaybackSource` + `MediaSession` foundation now; actual music playback deferred to next iteration | Keeps v1 focused while guaranteeing zero throwaway work (Author call) |
| Audio Output Badge | Read-only active output indicator via `AudioManager.getDevices(GET_DEVICES_OUTPUTS)`; tapping opens Android's system volume/output settings | `USAGE_MEDIA` + `MediaSession` must not use `MODE_IN_COMMUNICATION` voice-call routing hacks or require `BLUETOOTH_CONNECT` permission (Author call) |
| Assist Overlay Scope | `@listeningbook` command & `"Dengarkan"` player UI live in `AsistenScreen` only for v1; `RemAssistOverlayActivity` only updates its attachment menu label to include `.pdf`/`.txt` | Avoids duplicating `@` autocomplete and document-picker state in `AssistOverlayViewModel` while keeping shared PDF uploads working (Author call) |

---

## 6. Architecture & Component Design

### 6.1 Offline PDF & Document Extraction (`ChatAttachmentStorage`, `ChatDocumentProcessor`)
- **Dependency:** Add `com.tom-roush:pdfbox-android` to `android/gradle/libs.versions.toml` and `android/app/build.gradle.kts`. Initialize `PDFBoxResourceLoader.init(applicationContext)` lazily on `Dispatchers.IO` before parsing.
- **MIME & Extension Support:**
  - Extend `ChatAttachmentStorage.SUPPORTED_DOCUMENT_MIME_TYPES` to include `"application/pdf"`.
  - Extend `ChatDocumentProcessor.documentExtension(...)` and `normalizeExtensionFromNameOrMime(...)` to recognize `"pdf"` and `"txt"` in addition to `"md"` and `"json"`.
  - Update the attachment menu label in `AsistenScreen` and `RemAssistOverlayActivity` from `"Dokumen (.json / .md)"` to `"Dokumen (.pdf / .md / .txt / .json)"`.
- **PDF Ingestion (`ChatAttachmentStorage.saveDocumentFromUri`):**
  - Allow raw PDF input stream up to `25 MB` (`MAX_PDF_INPUT_BYTES = 25L * 1024L * 1024L`); keep `5 MB` cap for text formats and extracted UTF-8 output (`MAX_EXTRACTED_TEXT_BYTES = 5L * 1024L * 1024L`).
  - Parse pages sequentially with `PDDocument.load(inputStream)` + `PDFTextStripper`:
    - Extract page-by-page (`startPage = p`, `endPage = p`) so each non-empty page is formatted with a clean heading `## Halaman $p` (preserving natural paragraphs and de-hyphenating line breaks where appropriate).
    - If total extracted non-whitespace text is empty, close `PDDocument` and return `DocumentSaveResult.Error("PDF tidak memiliki teks yang dapat dibaca (kemungkinan hasil scan gambar).")`.
  - Write **only the extracted UTF-8 text** into `filesDir/chat_attachments/doc_<timestamp>_<hex8>__<safeDisplayName>.pdf`.
    - Because the stored payload is UTF-8 text while retaining the `.pdf` display extension, `displayNameForAttachment` shows `<name>.pdf`, `ChatDocumentCard` displays the `PDF` badge, `readPreparedDocument` loads in milliseconds without re-parsing binary PDF, `DocumentPreviewDialog` can preview/copy the text, `EcosystemBackupRepository` backs it up cleanly, and `RemChatOrchestrator` can still analyze it if the user asks LLM questions about it later.
- **PDF Chunking (`ChatDocumentProcessor`):**
  - Reuse `MarkdownReferenceChunker.chunk(..., maxChunkChars = DEFAULT_CHUNK_CHARS)` on the `## Halaman ...` / heading-structured extracted text so `.pdf` documents produce clean, navigable sections/chapters just like `.md`.

### 6.2 Speech Segmentation & Bookmarking (`DocumentSpeechPlanner`, `BookBookmarkStore`)
- **`DocumentSpeechPlanner` (pure Kotlin, unit-testable):**
  - Converts each `DocumentChunk` into an ordered list of speakable utterances (`List<String>`):
    - Strips markdown syntax via `IndonesianTtsNormalizer.stripMarkdown(...)` and removes noisy formatting artifacts (horizontal rules, table pipes, raw URLs simplified or skipped if purely decorative).
    - Splits into natural sentences/clauses (`.`, `!`, `?`, `;`, newline boundaries) bounded to ~220–260 characters per utterance so `LocalPiperTtsEngine.synthesize(...)` completes quickly (~0.4–1.2s per utterance), pause/skip feels immediate, and watchdog timeouts are never approached.
    - Estimates total character count & speaking duration for each chunk (scaled dynamically by `playbackSpeed`).
- **`BookBookmarkStore` (`asisten_prefs`):**
  - Stores JSON/string bookmark per `storageFilename`: `chunkIndex`, `sentenceIndex`, `playbackSpeed`, `updatedAt`.
  - Provides `pruneMissing(existingFilenames)` and `remove(storageFilename)` called when sessions/files are deleted.

### 6.3 Generic Media Architecture & Background Service (`data/audio/`)
- **Dependencies & Manifest:**
  - Add `androidx.media3:media3-session` (matching `media3 = "1.4.1"`) in `libs.versions.toml` and `app/build.gradle.kts`.
  - Add `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK` permissions in `AndroidManifest.xml`.
  - Register `RemMediaPlaybackService` in `AndroidManifest.xml` with `android:foregroundServiceType="mediaPlayback"` and `androidx.media3.session.MediaSessionService` intent filter.
- **Generic `PlaybackSource` Contract:**
  - `sealed interface PlaybackSource`:
    - `data class Document(val storageFilename: String, val title: String, val chunks: List<DocumentChunk>, val initialChunkIndex: Int, val initialSentenceIndex: Int) : PlaybackSource`
    - *(Future extension point)* `AudioFile(...)` / `Playlist(...)` backed by `ExoPlayer`.
- **`LocalPiperTtsEngine` Speed Support:**
  - Add optional `speed: Float = 1.0f` parameter (clamped to `0.5f..2.0f`, default `1.0f`) to `LocalPiperTtsEngine.synthesize(...)` and `generateWithWatchdog(...)`, forwarding it to `tts.generate(text = text, sid = 0, speed = speed)`.
- **Media3 `Player` Adapter (`DocumentBookPlayer` extending `SimpleBasePlayer`) + `RemMediaPlaybackService`:**
  - `RemMediaPlaybackService` extends `MediaSessionService` and owns a `MediaSession` whose active `Player` can be swapped or delegated between `DocumentBookPlayer` (for `PlaybackSource.Document`) and `ExoPlayer` (for future `AudioFile` sources).
  - `DocumentBookPlayer` (extending `androidx.media3.common.SimpleBasePlayer`):
    - Maps each `DocumentChunk` to a Media3 `MediaItem` (`MediaMetadata` with `title = chunk.title`, `albumTitle = doc.title`, `artist = "Rem Reader"`, `artworkData` = bundled Rem avatar PNG bytes so lock-screen & notification cards show Rem's artwork like a music player).
    - Advertises `COMMAND_PLAY_PAUSE`, `COMMAND_SEEK_TO_NEXT_MEDIA_ITEM` (next section/chunk), `COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM` (prev section/chunk, or restart current section if beyond sentence 2), `COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM` (maps scrubber/sentence jump within the active section), `COMMAND_SEEK_TO_MEDIA_ITEM` (jump directly to any section from the outline drawer), and `COMMAND_SET_SPEED_AND_PITCH` (`0.8f`, `1.0f`, `1.2f`, `1.5f`).
    - Runs synthesis + `AudioTrack` (`USAGE_MEDIA`, `CONTENT_TYPE_SPEECH`) on `Dispatchers.IO` inside the service scope with **1-utterance lookahead pipelining** (while utterance `N` plays on `AudioTrack`, utterance `N + 1` is synthesized concurrently via `LocalPiperTtsEngine` so transitions between sentences have zero awkward gap).
    - Handles Android `AudioFocus` (`AUDIOFOCUS_GAIN` — ducks or pauses on incoming phone calls / interruption, resumes or respects user pause) and `ACTION_AUDIO_BECOMING_NOISY` (auto-pauses when Bluetooth earbuds/headphones disconnect).
    - Coordinates with `TtsAudioManager`: before starting `DocumentBookPlayer`, stops any active `TtsAudioManager` chat/call playback so `LocalPiperTtsEngine` never contends; if user explicitly triggers chat/call TTS while reading, pauses `DocumentBookPlayer` cleanly.
    - Supports an in-service **Sleep Timer** (`Off`, `15 min`, `30 min`, `45 min`, `60 min`, `Akhir bagian ini`) that counts down even with screen off and pauses playback cleanly when expired.
    - Exposes a reactive `StateFlow<ListeningPlayerState>` via a lightweight singleton/repository (`RemMediaControllerHost` using `MediaController.Builder` + state bridge) so UI stays synchronized whether launched from notification tap, chat command, or background resume.
- **Notification Tap Action:**
  - Configure `MediaSession.setSessionActivity(pendingIntent)` opening `MainActivity` with an extra/action flag (`EXTRA_OPEN_LISTENING_PLAYER = true`) so tapping the lock-screen or shade media card brings the user straight back to the `ListeningPlayerSheet`.

### 6.4 Chat Integration, `@listeningbook` Command, and Lifecycle (`AsistenScreen`, `AsistenViewModel`)
- **`@` Command Input & Autocomplete (`AsistenScreen`):**
  - When `inputText` starts with or contains `@` at the active token (e.g. `@`, `@list...`), display a sleek floating suggestion row right above the chat input bar showing `@listeningbook` (`"Bacakan dokumen PDF/MD offline (gratis)"`).
  - **Two frictionless usage flows (zero LLM check):**
    1. **Upload + `@listeningbook`:** User types `@listeningbook` (with or without extra text) and attaches 1+ documents, then presses Send:
       - `AsistenViewModel.sendMessage()` intercepts `@listeningbook` **before** the `ApiKeyStore.isLlmConfigured(...)` gate!
       - If no document is attached yet (and no document exists in the current session), open the document picker (`OpenDocument` / `OpenMultipleDocuments` filtered to `.pdf`/`.md`/`.txt`/`.json`) or let user pick from documents already in the current session; once selected/uploaded, persist the user message bubble (with the document card, e.g. `"@listeningbook"` + `ChatDocumentCard`) in Room/temp chat so it remains accessible later, and immediately start playback + open `ListeningPlayerSheet`.
       - If a document is already attached in pending attachments, save the user message bubble without calling LLM, start `RemMediaControllerHost.playDocument(...)`, and open `ListeningPlayerSheet`.
       - If user sends `@listeningbook` with no pending attachment *and* the current session already has uploaded documents, automatically target the latest document in the session (or show a quick picker if >1) and start playback.
    2. **Direct "Dengarkan" Trigger on Existing Documents:**
       - Add a subtle **"Dengarkan"** icon/pill button on `ChatDocumentCard` (or in `DocumentPreviewDialog` top bar) so any previously uploaded `.pdf`/`.md` in chat can also be listened to in 1 tap without re-typing `@listeningbook`.
- **Local Piper Readiness Guard:**
  - Before starting playback, check `audioManager.getLocalPiperStatus().isInstalled`. If not installed, show a clear inline prompt/dialog explaining that `@listeningbook` requires the free offline Piper voice model, with a direct **"Buka Setelan Suara"** action that opens Settings → AI & Suara (`LocalPiperCard`) without touching LLM settings.
- **Foreground / Background Audio Lifecycle (`AsistenViewModel`):**
  - Update `setForegroundActive(false)` and `setAsistenTabActive(false)` so they only call `audioManager.stop()` for regular chat TTS—**never** stopping `RemMediaPlaybackService` when a listening book session is active!
  - Add a compact **Now Listening Mini-Bar** at the top of `AsistenScreen` (below top bar) whenever a book is actively playing or paused while the full player sheet is minimized, so the user can tap to re-open `ListeningPlayerSheet` or Play/Pause in 1 tap.
- **Full-Screen Player UI (`ListeningPlayerSheet`):**
  - Dark editorial surface matching Rem's design language (inspired by screenshot 1):
    - Top bar: Chevron-down (minimize to mini-bar/chat), `"Memainkan dari Dokumen"` + document title, overflow `⋮` menu (`"Lihat teks bagian ini"`, `"Hapus dokumen dari chat/penyimpanan"`).
    - Center hero: Rounded artwork card with Rem visual / subtle pulsing waveform ring while speaking + document type badge (`PDF` / `MD`).
    - Track/Section info: Current section title (`chunk.title`, e.g., `Halaman 3` or `Bab 2: Pembahasan`), document filename subtitle, bookmark/speed badge.
    - Progress bar: Sentence/progress slider within active section + left/right labels (`Kalimat 4/28` or elapsed/remaining estimate `~01:12 / ~04:30`).
    - Main controls: Speed toggle (`0.8x / 1.0x / 1.2x / 1.5x`), Previous section (`⏮`), Large Play/Pause button (`▶ / ⏸`), Next section (`⏭`), Sleep timer (`⏱` with modal picker).
    - Quick sentence steppers (`-1 kalimat` / `+1 kalimat` or tapping scrubber) for fine-grained re-listening.
    - Bottom utility row: Read-only active audio output badge (e.g., Bluetooth device `productName`/type or `Speaker` resolved from `AudioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)` without requiring `BLUETOOTH_CONNECT` or `MODE_IN_COMMUNICATION`; tapping opens Android's system volume/sound settings panel) + Section Queue / Daftar Bagian button (`☰`) opening a bottom sheet to jump to any page/chapter.
- **Assist Overlay (`RemAssistOverlayActivity`):** Only updates the `+` attachment label (`"Dokumen (.pdf / .md / .txt / .json)"`) so PDF ingestion works there too; `@listeningbook` command interception and `ListeningPlayerSheet` remain scoped to `AsistenScreen` in v1.

---

## 7. Left to the Builder
- Exact visual styling, colors, spacing, and subtle waveform animation inside `ListeningPlayerSheet` consistent with `ui/theme/`.
- Exact sentence-splitting thresholds (`220–260` chars) and character-per-second heuristic for estimated remaining time.
- Exact `NotificationChannel` ID/name (`rem_media_playback`) for `MediaSessionService` (respecting Android 13+ `POST_NOTIFICATIONS` runtime permission check if not yet granted).
- Unit tests covering:
  - `ChatDocumentProcessor` PDF text formatting & chunking + `.txt` support.
  - `DocumentSpeechPlanner` markdown stripping, sentence splitting, and time estimation.
  - `BookBookmarkStore` save/load/prune behavior.
  - `@listeningbook` interception bypassing `ApiKeyStore.isLlmConfigured(...)` in `AsistenViewModel` / helper.
