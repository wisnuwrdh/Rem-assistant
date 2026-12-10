# Document Upload (.json / .md) & Adaptive Long-Text Reading

**Goal:** Enable users to upload `.json` and `.md` analysis files directly in Rem Assistant's chat (main `AsistenScreen` and quick `RemAssistOverlayActivity`) so Rem can read and analyze long text reliably without hitting LLM context/token limits or requiring a Room database migration.

**Size:** Medium-small focused feature (no Room schema migration; backwards-compatible with existing `ChatMessageEntity.attachmentsJson` and ZIP v3 backup).

---

## 1. Approaches Considered

1. **Direct Context Injection + Auto-Truncate:** Inject raw text directly into the chat message turn up to a fixed char cap (~30k chars) and truncate the rest. Simple, but fails when analysis files exceed ~30 KB because middle/end sections are lost and follow-up turns waste tokens.
2. **Adaptive Hybrid — Direct Full-Text for Medium Files + Structural Outline & On-Demand Chunk Reader for Large Files *(Selected)*:**
   - Small/medium files (total ≤ 24,000 chars on the active user turn) are injected directly in full so Rem answers in 1 turn with zero extra roundtrip.
   - Large files (> 24,000 chars) are normalized/pretty-printed and split into structured chunks (`# / ## / ###` headings for `.md` via `MarkdownReferenceChunker`; top-level keys/array ranges for `.json`, with line fallback for malformed JSON). Rem receives a structural outline + Chunk 1, and uses `read_document` (or `[SEARCH:doc|...]` fallback) across multi-turn rounds to inspect specific chunks or search keywords.
   - In older turns of the 10-message history window, document bodies are compacted to a lightweight metadata stub while staying accessible on-demand via `read_document`.
3. **Permanent Room FTS4 Document Library:** Store all uploaded files in new Room + FTS4 tables and always query snippets. Rejected because it requires a Room v23 migration and hurts holistic reading of medium-sized analysis files.

---

## 2. Core Design

### Storage & Attachment Identification (`ChatAttachmentStorage` + `ChatDocumentProcessor`)
- **Zero-Migration Naming:** Keep `ChatMessageEntity.attachmentsJson` as `List<String>` via `ChatAttachmentsCodec`. Store documents in `filesDir/chat_attachments/` using `doc_<timestamp>_<hex8>__<safeDisplayName>.<ext>` (`.json` or `.md`). `EcosystemBackupRepository` and `deleteUnreferencedAttachments` automatically include/clean these files.
- **Validation & Limits:**
  - Accepted extensions: `.json`, `.md`, `.markdown` (normalized to `.md`), validated via `OpenableColumns.DISPLAY_NAME` / MIME fallback.
  - Max file size: `5 MB` (`5 * 1024 * 1024L`) UTF-8 text; reject empty files or binary payloads containing NUL bytes.
  - Slot limits: `MAX_ATTACHMENTS_PER_MESSAGE = 2` images and `MAX_DOCUMENTS_PER_MESSAGE = 2` documents per message (independent quotas).

### Adaptive Reading & Chunking (`ChatDocumentProcessor` & `ChatDocumentReader`)
- **Markdown Chunking:** Reuse `MarkdownReferenceChunker.chunk(..., maxChunkChars = 2400)` with a line-based fallback when no headings produce chunks.
- **JSON Structuring & Chunking:** Pretty-print valid JSON (`Json { prettyPrint = true }`) for readable display and chunking; split `JsonObject` by top-level keys (sub-chunking huge arrays/objects) and `JsonArray` by index slices (`[0..9]`, etc.), falling back to line chunks on malformed/NDJSON input.
- **Turn Budgeting (`RemChatOrchestrator.buildHistoryTurns`):**
  - Latest user turn with total formatted document chars `<= 24,000`: inject full formatted text directly in the turn.
  - Large files (`> 24,000` chars) or overflow when multiple documents exceed budget: inject structured outline (chunk index, section titles, char counts) + Chunk 1 + instruction to call `read_document`.
  - Older turns in the 10-message window: compact document body to a short metadata stub (`[Lampiran dokumen tersimpan: <name> (<size>, <N> bagian) ...]`) so follow-up turns stay lean while still allowing `read_document` re-reads.
  - Keep `hasVisionInputs` strictly `false` when only documents are attached (only image attachments trigger `imageDataUrls` / vision model routing).
  - Keep `lastUserText` for skill/app-open/voice-clip heuristics based on raw user prompt text rather than injected document bodies.

### Tool Calling & Fallback (`ToolCallingModels`, `ToolCallMapper`, `SseTagParser`, `RemPromptBuilder`)
- Add `read_document(file?, chunk?, query?)` to `ALL_TOOLS` and `TEMPORARY_TOOLS` (leaving `READ_ONLY_TOOLS` untouched), exposed dynamically via `toolsForContext(..., includeReadDocument = hasSessionDocuments)`.
- Map `read_document` and `[SEARCH:doc|...]` (`doc`, `docs`, `dokumen`, `file`, `lampiran`) to `SearchQueryAction(scope = "doc", query = ...)` supporting `file=...;chunk=...;q=...` (single chunk, short range like `2-3`, outline, or keyword search with `HybridSearchScorer`).
- Allow up to 5 search/read rounds when reading documents (`scope == "doc"`), with `4,500` chars per doc read output and `12,000` chars `accumulatedSearch` cap for document context.
- Record `ChatContextTraceItem(kind = "doc", ...)` (`kindLabel("doc") = "Dokumen"`).

### UI (`AsistenScreen`, `AsistenViewModel`, `RemAssistOverlayActivity`, `AssistOverlayViewModel`)
- Add **"Dokumen (.json / .md)"** option in the `+` attachment menu using `ActivityResultContracts.OpenMultipleDocuments()`.
- Render document cards in the pending attachment strip and user chat bubbles (with format badge `JSON`/`MD`, filename, size, and remove button when pending).
- Add `DocumentPreviewDialog` when tapping a document card to inspect formatted/readable text and copy contents.
- Sync overlay (`RemAssistOverlayActivity` / `AssistOverlayViewModel`) with document upload, pill labels, and bubble counts.
