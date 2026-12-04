# Dynamic Skill + Reference System Design

**Goal:** Upgrade Rem Assistant's skill architecture to decouple behavioral instructions (`SKILL.md`) from modular Markdown knowledge bases (`references/*.md`), allowing token-efficient, on-device retrieval across built-in skills, an Android SAF external folder, and user/Rem-created internal skills—complete with an interactive Meta-Skill builder and ecosystem backup integration.

---

## 1. Goals, Non-Goals, & Anti-Goals

### Goals
- Support three concurrent skill sources:
  1. **Built-in (`BUILTIN`)**: Preserve all 5 existing skills in `assets/skills/` (keeping `digital-twin-interviewer` exclusive to *Sesi Kenali Aku*) and add 1 new built-in Meta-Skill (`rem-skill-architect`).
  2. **External HP Folder (`EXTERNAL_SAF`)**: One-time folder selection via Android `OpenDocumentTree` (`ACTION_OPEN_DOCUMENT_TREE`), where each subfolder with `SKILL.md` and optional `references/*.md` is incrementally synced (read-only) into local storage & FTS4.
  3. **Internal / In-App & Rem-Created (`INTERNAL`)**: Skills created/edited in `Setelan` or generated directly in chat by Rem, plus `.md` reference files attached to any skill (via in-app import, editor, or Rem's incremental feeding).
- Provide **Micro-Chunking + Zero-Roundtrip Pre-Retrieval** using SQLite FTS4 + `IndonesianQueryExpander` + `HybridSearchScorer`, injecting at most 2–3 relevant reference chunks ephemerally per turn.
- Persist active skill continuity at the session level (`ChatSessionEntity.activeSkillIdsJson`) so multi-turn interviews (2–3 turns in Meta-Skill) and brief follow-up replies do not drop active skills mid-conversation and benefit from LLM prompt prefix caching.
- Reorder `RemPromptBuilder` so static blocks (`BASE_SYSTEM_PROMPT`, active `SKILL.md` instructions) appear before volatile blocks (time, module summaries, retrieved chunks), and prune unrelated productivity modules when active skills declare target `modules`.
- Add a dedicated **Keahlian & Referensi** sub-page in `Setelan` and include internal skills/references + session active skills in ZIP v3 & Google Drive backups.

### Non-Goals
- Two-way write-back to external SAF folders (external HP folders are read-only synced; in-app/Rem edits or reference additions are stored internally).
- Standalone/skill-less global `.md` references retrieved when no skill is active (every reference `.md` is always bound to a skill to keep retrieval focused and token-frugal).
- Parsing binary formats (PDF, DOCX, EPUB) or running local neural embedding models for vector search.

### Anti-Goals
- Injecting entire `references/*.md` files on every turn.
- Persisting injected reference chunk text into `chat_messages`, `conversationTurns`, or `rollingSummary`.
- Breaking or altering the exclusivity of `digital-twin-interviewer` to *Sesi Kenali Aku*.

---

## 2. Approaches Considered

1. **Unified Room v20 + FTS4 Store with Internal File Mirror** *(Selected)* — Store skill metadata, `SKILL.md` content, chunked references, `@Fts4` virtual index, and session `activeSkillIdsJson` in `AssistantDatabase` (v20), while keeping editable/backupable Markdown files under `filesDir/skills/<slug>/`. Fast SQLite FTS4 querying, zero SAF I/O during chat, consistent with the 5 existing FTS4 tables (`Kronik`, `IdeKu`, `Chat`, `KG`, `UserMemory`), and clean backup integration.
2. **File-Based Markdown Store + In-Memory JSON Index** — Avoids a Room migration, but requires loading/scanning all reference chunks in RAM during chat and diverges from the app's existing FTS4 search architecture.

---

## 3. Architecture & Data Model

### 3.1 Room Schema (`AssistantDatabase` v19 → v20)

Migrate `AssistantDatabase` from version 19 to 20:
- Alter `chat_sessions` (`ChatSessionEntity`): add `activeSkillIdsJson: String = "[]"` (stores ordered JSON array of active skill IDs for multi-turn continuity; also added as optional default `"[]"` field on `AsistenBackupSessionDto`).
- Add entities in `data/local/SkillEntities.kt` (plus FTS4 entity in `FtsEntities.kt`) and `SkillDao`:

1. **`SkillEntity` (`skills`)**:
   - `id: String` (PK, normalized slug, e.g. `cucimoney-financial-advisor` or `copywriting-jualan`)
   - `title: String`
   - `description: String`
   - `sourceType: String` (`"BUILTIN"`, `"EXTERNAL_SAF"`, `"INTERNAL"`)
   - `enabled: Boolean` (default `true`)
   - `isExclusive: Boolean` (`true` only for `digital-twin-interviewer`; `false` for `rem-skill-architect` and normal skills)
   - `triggersJson: String` (JSON array of trigger keywords/phrases from frontmatter)
   - `modulesJson: String` (JSON array of linked module keys: `kronik`, `linkku`, `cuci`, `ideku`, `dailyos`, `kg`, `device`, or `none`)
   - `body: String` (Markdown body of `SKILL.md` with frontmatter stripped)
   - `rawMarkdown: String` (full `SKILL.md` including frontmatter for viewer/editor)
   - `externalTreeUri: String?` (for `EXTERNAL_SAF` tracking)
   - `contentHash: String` (SHA-256 of `SKILL.md` for incremental sync)
   - `updatedAt: Long`

2. **`SkillReferenceChunkEntity` (`skill_reference_chunks`)**:
   - `id: Long` (PK autoGenerate)
   - `skillId: String` (indexed, linked to `skills.id`)
   - `fileName: String` (e.g. `hook-formulas.md`)
   - `sourceOrigin: String` (`"EXTERNAL_SAF"` or `"INTERNAL"`)
   - `sectionTitle: String` (heading breadcrumb, e.g. `Hook Formula > Curiosity Gap`)
   - `chunkIndex: Int` (order within file)
   - `content: String` (clean chunk body)
   - `charCount: Int`
   - `fileHash: String` (SHA-256 of source `.md` file)
   - `fileModifiedAt: Long`

3. **`SkillReferenceFtsEntity` (`skill_reference_fts`)**:
   - `@Fts4(contentEntity = SkillReferenceChunkEntity::class)`
   - Columns: `skillId`, `fileName`, `sectionTitle`, `content`.

**Collision, Ownership & Lifecycle Rules *(Builder Calls)*:**
- **Slug Priority (`BUILTIN` > `INTERNAL` > `EXTERNAL_SAF`):**
  - Built-in slugs (`digital-twin-interviewer`, `weekly-life-review`, `cucimoney-financial-advisor`, `kronik-reflection-therapist`, `ideku-execution-strategist`, `rem-skill-architect`) are reserved for `BUILTIN`.
  - If an `EXTERNAL_SAF` folder uses a slug already occupied by `BUILTIN` or `INTERNAL` (or if an `INTERNAL` skill is later created/restored with a slug currently held by `EXTERNAL_SAF`), the external skill is deterministically assigned `ext-<slug>` (and its `EXTERNAL_SAF` chunks move to `ext-<slug>`).
- **References Always Bound to a Skill:** Every `SkillReferenceChunkEntity` belongs to a valid `SkillEntity.id`. References added in-app or by Rem (`append_reference` / `replace_reference`) to **any** skill (`BUILTIN`, `EXTERNAL_SAF`, or `INTERNAL`) are written to `filesDir/skills/<skillId>/references/<fileName>` with `sourceOrigin = "INTERNAL"`.
- **Reference Filename Shadowing:** Reference uniqueness is `(skillId, fileName, sourceOrigin)`. If an `INTERNAL` reference has the same `fileName` as an `EXTERNAL_SAF` reference on the same skill, `INTERNAL` shadows `EXTERNAL_SAF` in both UI listing and FTS4 retrieval filtering (user/Rem edits win without writing to SAF).
- **Orphan Prevention on SAF Removal / Restore:** Incremental SAF sync only deletes rows where `sourceOrigin == "EXTERNAL_SAF"`. If an `EXTERNAL_SAF` skill is deleted/unlinked from the HP folder (or if a backup restores `assistant/skills/<slug>/references/*.md` without a `SKILL.md`), and `INTERNAL` references exist for that `slug`, the sync/restore manager **promotes or creates a minimal `INTERNAL` placeholder `SkillEntity`** (`sourceType = "INTERNAL"`, `enabled = true`) rather than cascading deletes or leaving invisible orphan chunks. Only `EXTERNAL_SAF` skills with zero `INTERNAL` references are removed.
- **In-App Editing Rules:**
  - `INTERNAL` skills: full edit (`SKILL.md` + `references/*.md`) and delete.
  - `BUILTIN` & `EXTERNAL_SAF` skills: `SKILL.md` is read-only preview (with *"Duplikasi ke Skill Internal"* action in Setelan), while attached `INTERNAL` references can be added/edited/deleted freely. If Rem receives `manage_skill(action="update_skill")` targeting a `BUILTIN` or `EXTERNAL_SAF` skill, `RemActionDispatcher` auto-forks it into a new `INTERNAL` skill (`<slug>-custom` or incremented suffix) so read-only originals remain untouched.

### 3.2 Frontmatter & Micro-Chunking (`data/skills/`)

- **`SkillMarkdownParser`**:
  - Parses optional YAML-like frontmatter (`--- ... ---`) supporting `name`, `description`, `triggers` (inline `[a, b]` or multiline `- item`), and `modules` (inline `[cuci, ideku]` or multiline `- item`).
  - Built-in `assets/skills/*.md` files are updated with explicit `modules` (and `triggers` alongside existing heuristics) so module pruning and Setelan display behave uniformly across all skills.
  - Remains backward-compatible when external/imported `SKILL.md` files only declare `name` and `description` (or omit frontmatter altogether).
- **`MarkdownReferenceChunker`**:
  - Splits Markdown by `#`, `##`, `###` headings into self-contained micro-chunks while tracking heading hierarchy (`H1 > H2 > H3`).
  - Target chunk size: **300–900 characters** (max hard cap `1100` chars).
  - Sections exceeding `1100` chars are split on blank-line paragraph boundaries (never splitting inside fenced code blocks unless a single block exceeds cap).
  - Heading-only stubs (`< 80` chars) with immediate subheadings are folded into the breadcrumb rather than emitted as empty chunks.

### 3.3 External Folder Incremental Sync (`ExternalSkillSyncManager`)

- Uses `ActivityResultContracts.OpenDocumentTree` in `SetelanScreen` + `contentResolver.takePersistableUriPermission(..., FLAG_GRANT_READ_URI_PERMISSION)`.
- Persists tree URI, `lastSyncAt`, and `lastSyncStatus` in `asistenPrefs`.
- Sync algorithm (on `Dispatchers.IO`):
  1. Walk immediate child directories of root tree (`DocumentFile.fromTreeUri`). Each directory containing `SKILL.md` is a skill candidate.
  2. Read `SKILL.md` metadata (`lastModified`, size) and compute SHA-256 `contentHash` only if changed or missing from `skills`.
  3. Walk optional `references/` child directory for `*.md` files; check `(fileName, fileModifiedAt, fileHash)` against existing `EXTERNAL_SAF` chunks in `SkillDao`. Re-chunk and replace chunks only for modified/new files; delete `EXTERNAL_SAF` chunks for removed files.
  4. Reconcile removed `EXTERNAL_SAF` skills per the orphan-prevention rule above.
- Triggered automatically (non-blocking, throttled e.g. min 30s interval on app launch / Asisten open when URI is set) and manually via *"Sinkronkan Sekarang"* button in `Setelan`.

---

## 4. Token-Saving Retrieval & Prompt Assembly

### 4.1 Multi-Turn Skill Selection (`RemSkillRegistry` & `RemSkillSelector`)

- Maintains an in-memory snapshot of `SkillEntity` rows (including `enabled` flags, refreshed on DB mutation/sync) so selection during chat has zero disk/SAF latency.
- **Matching & Ranking *(Builder Call)*:**
  1. **Exclusive Mode:** If `isKenaliAku` (or session title contains `"Kenali Aku"`): return only `digital-twin-interviewer` (bypassing session stickiness and normal skills).
  2. Filter to `enabled == true && isExclusive == false`.
  3. **Message-level Candidates & Scoring:**
     - `rem-skill-architect` gets highest priority if session title is `"Buat Skill Baru"` or user message expresses skill/reference creation or incremental feeding intent (e.g. `"buatkan skill"`, `"bikin skill"`, `"simpan ke referensi skill"`, `"tambahkan ke referensi"`).
     - Built-in heuristic rules (`RemSkillSelector` existing CuciMoney/Kronik/IdeKu/Weekly Review matchers) contribute a high relevance score when matching their respective built-in skills.
     - Frontmatter `triggers` (case-insensitive phrase/keyword match) contribute high relevance score for any enabled skill.
     - **Description/Title Fallback:** If a skill has no `triggers` (e.g., standard `name` + `description` `SKILL.md`) or no trigger matched, score expanded tokens (`IndonesianQueryExpander.expandTokens`) of `currentUserText` against `title` + `description` (requiring >= 2 meaningful token hits or strong phrase match to avoid false positives).
  4. **Multi-Turn Session Continuity (`ChatSessionEntity.activeSkillIdsJson`):**
     - If `rem-skill-architect` is currently active in the session (`activeSkillIdsJson` contains `"rem-skill-architect"`), keep it locked across follow-up turns until `manage_skill` successfully saves a skill OR the user explicitly cancels/changes topic (e.g. `"batal"`, `"ganti topik"`).
     - Otherwise, if the current message matches >= 1 skill from step 3, update `activeSkillIdsJson` to the top-ranked matches (`maxSkills = 2`).
     - If the current message matches **no** new skill (e.g., user tapped a `[CHOICES]` chip or replied briefly like `"lanjut"`, `"ya pakai opsi 2"`, `"jelasin poin pertama"`), reuse the session's persisted `activeSkillIdsJson` (up to `maxSkills = 2`, provided they are still enabled). If the message is an unrelated greeting or explicit topic shift with zero overlap to active skill modules/references, clear/keep empty cleanly.
  5. Cap final selection at `maxSkills = 2`, total skill body char budget `2600`.

### 4.2 Zero-Roundtrip Pre-Retrieval (`SkillReferenceRetriever`)

- Before the first LLM API call in `RemPromptBuilder.buildPersonalizedPrompt`:
  1. Collect `activeSkillIds` resolved for this turn.
  2. If any active skill has indexed chunks (`SkillDao.countChunksForSkills(activeSkillIds) > 0`), run `SkillReferenceRetriever.retrieveTopChunks(query = currentUserText, skillIds = activeSkillIds, maxChunks = 3, maxTotalChars = 1800)`:
     - Exclude shadowed `EXTERNAL_SAF` files when an `INTERNAL` file with the same `(skillId, fileName)` exists.
     - Build FTS4 match query via `IndonesianQueryExpander.buildFts4MatchQuery(query)` (plus fallback fetch of skill chunks when query is short/broad so top relevant chunks are still scored).
     - Score candidates using `HybridSearchScorer` (keyword/BM25-style TF + expanded Indonesian tokens + `sectionTitle` boost, without heavy age decay since reference docs are timeless).
     - Return top **2–3 chunks** (`score > threshold`) formatted with `[Skill: <title> | File: <fileName> | Bagian: <sectionTitle>]`.
- **On-Demand Fallback (`search_archive` / `[SEARCH:skills|...]`):**
  - `LocalArchiveSearchEngine` adds `scope == "skills"` (supports `skill=<id>;q=<query>` or free query across enabled skills' chunks, up to 6 results) so Rem can dig deeper if pre-retrieved chunks are insufficient.
  - `RemToolDefinitions.ALL_TOOLS` adds `"skills"` to `search_archive`'s `scope` enum.

### 4.3 Cache-Friendly Prompt Ordering & Module Pruning (`RemPromptBuilder`)

Reorder sections inside `buildPersonalizedPrompt`:
1. **Static Prefix (Cacheable across turns):**
   - `BASE_SYSTEM_PROMPT`
   - `NATIVE_TOOL_ADDENDUM` (if active) / `CALL_MODE_ADDENDUM` (if active)
   - **Active `SKILL.md` instructions** (`## Panduan Keahlian Aktif (...)`)
2. **Dynamic / Per-Turn Tail:**
   - `Konteks Waktu Saat Ini` + `Jeda sejak pesan terakhir` + `Nama pengguna`
   - `Konteks Lampiran Gambar`
   - `Ringkasan Memori`, `Otak Digital`, `Sesi Kenali Aku` / `kgMicroQuestions`
   - `Memori Personal SQLite`, `Ringkasan Sesi`
   - **Productivity Modules** (`Kronik`, `LinkKu`, `CuciMoney+`, `IdeKu`, `Daily OS`):
     - Compute `effectiveDomains = detectFocusedDomains(currentUserText) + activeSkills.flatMap { parseModules(it) }`.
     - Enable `useSelectiveBudget` if `effectiveDomains` is non-empty OR if any active skill explicitly declares `modules` (including `["none"]`) and no `"all"` / weekly review trigger is active, so unrelated modules collapse to their 1-line summaries.
   - `Pengingat Terjadwal Rem`
   - **Ephemeral Skill References** (`## Referensi Keahlian Relevan (Sementara)` — top 2–3 pre-retrieved chunks)
   - `Hasil Pencarian Arsip Lokal` (if `searchContextOverride` present)
   - Final financial rules & `actionRetryCorrection`.

**Ephemeral Guarantee:** Pre-retrieved chunks exist strictly in the `systemPrompt` string constructed inside `RemChatOrchestrator.streamReply` and are never written to `chat_messages`, `conversationTurns`, or `MemoryClient`.

---

## 5. Meta-Skill Pembuat Skill & Action Protocol

### 5.1 Meta-Skill (`assets/skills/rem-skill-architect.md`)

- **Triggers:** Chat requests to create a skill / add a reference, OR clicking **"+ Buat Skill dengan Rem"** in `Setelan` (which navigates to the `Asisten` tab and calls `AsistenViewModel.startSkillCreatorSession()`, starting a session titled `"Buat Skill Baru"` with `activeSkillIdsJson = ["rem-skill-architect"]`).
- **Workflow inside `SKILL.md`:**
  1. Read existing personal context already in prompt (*Otak Digital*, *Memori*, *IdeKu* active projects) so Rem starts informed.
  2. Ask **2–3 short clarification turns** using `[CHOICES:single|...]` / `[CHOICES:multi|...]` (first-person user options) covering: (a) specific goal & target scope/modules, (b) preferred output format / tone / hard anti-rules, (c) initial reference material (paste text, URL via `read_url`, Kronik notes, or start empty).
  3. Present a concise **plain-text** preview of the planned skill (respecting `BASE_SYSTEM_PROMPT`'s no-markdown rule for user-facing chat text) and ask confirmation.
  4. Once approved, persist `SKILL.md` + optional initial `references/*.md` via `manage_skill` tool (or `[SKILL_SAVE]...[/SKILL_SAVE]` fallback) and confirm it is saved and indexed.
- **Incremental Feeding:** At any point in chat, when the user asks Rem to distill chat conclusions, a Kronik entry (`[SEARCH:kronik|...]`), or a LinkKu/web URL (`read_url`) into an existing skill's references, Rem uses `manage_skill(action="append_reference", ...)` (or `[SKILL_SAVE]` with `action="append_reference"`).

### 5.2 Action Protocol (`ToolCallingModels`, `ToolCallMapper`, `SseTagParser`, `RemActionDispatcher`)

- **Native Tool (`RemToolDefinitions`):**
  Add tool `manage_skill`:
  - `action` (required): `"create_skill" | "update_skill" | "append_reference" | "replace_reference"`
  - `slug`: kebab-case identifier (auto-slugified from `title` if omitted on create)
  - `title`: human-readable skill name
  - `description`: 1-sentence summary of when to use
  - `triggers`: comma-separated or JSON array of trigger phrases
  - `modules`: comma-separated or JSON array (`kronik,linkku,cuci,ideku,dailyos,kg,device`)
  - `instructions`: full Markdown body of `SKILL.md` (dispatcher generates clean YAML frontmatter)
  - `ref_filename`: e.g. `ringkasan-buku.md` (auto-normalized `.md`)
  - `ref_title`: sub-heading `## <ref_title>` when appending
  - `ref_content`: Markdown reference content
- **Fallback Text Block Tag (`SseTagParser`):**
  - Paired block tag `[SKILL_SAVE]{...json...}[/SKILL_SAVE]` (supports multiline Markdown safely without colliding with single-line `[TAG:...]` regexes).
  - `visibleTextDuringStream` strips `[SKILL_SAVE][\s\S]*?(\[/SKILL_SAVE]|$)` so raw JSON/Markdown never flashes on screen during streaming.
  - `parseFinal` extracts and deserializes `[SKILL_SAVE]...[/SKILL_SAVE]` payloads into `List<SkillChatAction>` and merges with `ToolCallMapper`.
- **`RemActionDispatcher` Execution:**
  - Writes `SKILL.md` and/or `references/<ref_filename>` to `filesDir/skills/<slug>/`, updates `SkillEntity` (auto-forking if `update_skill` targets `BUILTIN`/`EXTERNAL_SAF`), runs `MarkdownReferenceChunker` + `SkillDao` FTS4 re-index immediately, clears `"rem-skill-architect"` lock if active, and returns `executedSummaries` + toast banner (`"Skill '<title>' disimpan & diindeks"` or `"Referensi ditambahkan ke '<title>'"`).

---

## 6. Setelan UI & Backup Integration

### 6.1 `SetelanScreen` (`SetelanSubPage.KEAHLIAN_REFERENSI`)

- Add `KEAHLIAN_REFERENSI("Keahlian & Referensi", "Skill dinamis, folder HP, & referensi Markdown")` to `SetelanSubPage` and show a summary card in the Settings Hub (keeping `skillsEnabled` synchronized cleanly).
- Sub-page layout:
  1. **Status & Global Toggle:** Switch *"Aktifkan Keahlian Adaptif (Skills)"*.
  2. **Folder Eksternal HP (SAF):** Button *"Pilih Folder Skill di HP"* (`OpenDocumentTree`), current folder display name, last sync timestamp & file/skill count, and *"Sinkronkan Sekarang"* button.
  3. **Buat & Impor:** Primary CTA **"+ Buat Skill dengan Rem"** (closes Setelan/switches to Asisten tab and invokes `startSkillCreatorSession()`), plus secondary buttons **"+ Buat Manual"** and **"Impor .md"**:
     - **"Impor .md"** (`OpenDocument` for `text/markdown`, `text/plain`, `*/*`): parses the selected `.md` file; if it contains valid `SKILL.md` frontmatter (`name` + `description`/`triggers`/`modules`), imports directly as a new `INTERNAL` skill (auto-slugified); otherwise opens a picker dialog *"Pasang referensi ini ke Skill mana?"* (listing installed skills + option *"Buat Skill Baru dari Catatan Ini"*).
  4. **Daftar Keahlian Terpasang:** Cards badged by source (`Bawaan`, `Folder HP`, `Buatan Sendiri`), showing title, module chips, reference file & chunk count, per-skill enable/disable switch, and tap-to-open **Skill Detail & Editor Sheet/Dialog**:
     - **Instruksi (`SKILL.md`)**: editable fields (title, triggers, modules, instructions) for `INTERNAL` skills; read-only viewer + *"Duplikasi ke Internal"* button for `BUILTIN` / `EXTERNAL_SAF`.
     - **Referensi (`references/*.md`)**: list of `.md` files (showing `Internal` vs `Folder HP` origin, with `Internal` shadowing `Folder HP` on same filename), **"+ Tambah / Impor .md"** button, and tap to view/edit/delete internal reference files.

### 6.2 Backup & Restore (`EcosystemBackupRepository`)

- **Export:** Include `skills_meta.json` (enabled map for all skills + metadata for internal skills) and all files under `filesDir/skills/` as ZIP entries `assistant/skills/<slug>/SKILL.md` and `assistant/skills/<slug>/references/<file>.md`. Also include `activeSkillIdsJson` in `AsistenBackupSessionDto`.
- **Import:** Respect existing `replaceExisting` vs merge semantics; unpack `assistant/skills/...` into `filesDir/skills/`, restore `enabled` preferences from `skills_meta.json`, apply the orphan-prevention placeholder rule for any `references/*.md` without `SKILL.md`, and run internal skill + FTS4 re-indexing so restored skills/references work immediately offline (both Local ZIP and Google Drive Cloud Backup reuse `exportEcosystemZipBytes` / `importEcosystemZipBytes`).

---

## 7. Verification & Automated Testing Plan

- `SkillMarkdownParserTest`: Frontmatter parsing (`triggers`, `modules`, `name`, `description`), stripping frontmatter, handling missing/malformed frontmatter.
- `MarkdownReferenceChunkerTest`: Heading hierarchy breadcrumbs (`#` / `##` / `###`), oversized paragraph splitting, fenced code block preservation, short stub folding.
- `SkillReferenceRetrieverTest` & `SkillRegistryTest`: Dynamic trigger + `description` fallback matching, multi-turn `activeSkillIdsJson` stickiness, `digital-twin-interviewer` exclusivity to *Sesi Kenali Aku*, Indonesian query expansion + scoring relevance for reference chunks, char budget enforcement.
- `SseTagParserSkillTest` & `ToolCallMapperSkillTest`: Parsing `[SKILL_SAVE]{...}[/SKILL_SAVE]` (including multiline Markdown & hiding partial tags during streaming) and mapping `manage_skill` native tool calls.
- `RemPromptBuilderSkillTest`: Static-first section ordering (skill body before current time), selective module pruning driven by `skill.modules`, and verification that ephemeral reference chunks are not persisted to `ChatDao` messages.
