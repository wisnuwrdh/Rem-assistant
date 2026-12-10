# Document Upload (.json / .md) Implementation Plan

> **For agentic workers:** Implement incrementally with clean pure-JVM helpers and unit tests, keeping existing Room v22 schema and existing tool/backup contracts intact.

**Goal:** Add `.json` and `.md` document upload to Rem chat & overlay with adaptive full-text injection for small/medium files and structured chunking + on-demand `read_document` / `[SEARCH:doc|...]` retrieval for large analysis files.

---

### Task 1: Pure-JVM Document Processor & Reader
- Create `android/app/src/main/java/com/ecosystemku/assistant/data/local/ChatDocumentProcessor.kt`:
  - Attachment classification & display-name helpers (`isDocumentAttachment`, `isImageAttachment`, `displayNameForAttachment`, `documentExtension`, `buildDocumentStorageFilename`, `formatFileSize`).
  - UTF-8 BOM stripping, binary/NUL validation, `.json` pretty-printing (with graceful fallback), and `.md`/`.json` structured chunking (`chunkDocument`, `buildLargeDocumentOverview`, `buildHistoryStub`, `formatBytes`).
  - On-demand `queryDocuments` supporting outline, chunk number / short range (`2` or `2-3`), and keyword search via `HybridSearchScorer`.
- Add unit tests in `android/app/src/test/java/com/ecosystemku/assistant/data/local/ChatDocumentProcessorTest.kt`.

### Task 2: Storage Layer (`ChatAttachmentStorage`) & Trace Label (`ChatMessageEntity`)
- Update `ChatAttachmentStorage.kt`:
  - Add `MAX_DOCUMENTS_PER_MESSAGE = 2`, `MAX_DOCUMENT_BYTES = 5 * 1024 * 1024L`, `SUPPORTED_DOC_MIME_TYPES`.
  - Add `DocumentImportResult` sealed interface & `saveDocumentFromUri(context, uri)` resolving display name via `OpenableColumns.DISPLAY_NAME`, validating `.json`/`.md` extension and UTF-8 text, and writing `doc_...` file into `chat_attachments/`.
  - Add `readDocumentText(context, filename)`.
- Update `ChatMessageEntity.kt`:
  - Add `"doc" -> "Dokumen"` in `ChatContextTraceCodec.kindLabel`.

### Task 3: Tool Schema, Parser, Prompt Builder, & Orchestrator
- Update `ToolCallingModels.kt`:
  - Add `read_document` tool to `ALL_TOOLS` and `TEMPORARY_TOOLS` (NOT `READ_ONLY_TOOLS`).
  - Add `includeReadDocument: Boolean = false` parameter to `toolsForContext`.
- Update `ToolCallMapper.kt` & `SseTagParser.kt`:
  - Map `read_document` tool calls and `[SEARCH:doc|...]` / `docs` / `dokumen` / `file` / `lampiran` aliases.
- Update `RemPromptBuilder.kt`:
  - Separate image vs document attachments in `PromptBuildRequest` / `buildPersonalizedPromptWithMeta` so document attachments inject `## Konteks Lampiran Dokumen` instead of `## Konteks Lampiran Gambar`.
- Update `RemChatOrchestrator.kt`:
  - Update `buildHistoryTurns` to filter images strictly for `imageDataUrls` (`hasVisionInputs` false for docs), inject full text (`<= 24_000` chars) or structural overview + Chunk 1 on the active user turn, and compact older document turns to metadata stubs.
  - Route `scope == "doc"` search actions to `ChatDocumentProcessor.querySessionDocuments(...)` across all session document files, supporting up to 5 rounds when reading documents, larger `doc` output budget, and `doc` status/trace items.
  - Keep raw user text separate from injected document content for heuristics (`explicitSkillDismissal`, `shouldIncludeManageSkill`, `shouldAllowOpenApp`, `selectChatVoiceClip`).
- Add unit tests in `ToolCallMapperTest.kt` / `SseTagParserTest.kt` (or a dedicated `ChatDocumentToolTest.kt`).

### Task 4: ViewModels & Jetpack Compose UI
- Update `AsistenViewModel.kt` & `AssistOverlayViewModel.kt`:
  - Add `addPendingDocumentUris(uris: List<Uri>)` with independent `MAX_DOCUMENTS_PER_MESSAGE` limit and informative error banners.
  - Update session auto-title fallback (`"Lampiran Dokumen: ..."` vs `"Lampiran Gambar"`).
- Update `AsistenScreen.kt`:
  - Add `"Dokumen (.json / .md)"` menu item with `ActivityResultContracts.OpenMultipleDocuments()` in `ChatInputCapsule`.
  - Update `+` button availability and placeholder text for documents.
  - Render compact document cards in pending attachment strip and user chat bubbles.
  - Add `DocumentPreviewDialog` to read & copy uploaded `.json`/`.md` content cleanly.
- Update `RemAssistOverlayActivity.kt`:
  - Add `"Dokumen (.json / .md)"` menu item, document pill labels, and accurate attachment summary text.

### Task 5: Documentation Sync
- Update `README.md` and `android/README.md` (if applicable) to document the `.json`/`.md` upload and adaptive document reader feature.
