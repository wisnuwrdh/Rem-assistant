# Dynamic Skill + Reference System Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the Dynamic Skill + Reference architecture for Rem Assistant—supporting built-in, read-only external SAF folder, and internal/Rem-created skills with heading-based micro-chunking, SQLite FTS4 pre-retrieval, cache-friendly prompt assembly, Meta-Skill creation/incremental feeding, a Setelan management UI, and ZIP/Drive backup integration.

**Architecture:** Unify all 3 skill sources inside Room v20 (`SkillEntity`, `SkillReferenceChunkEntity`, `SkillReferenceFtsEntity`, and `ChatSessionEntity.activeSkillIdsJson`) backed by an internal Markdown store (`filesDir/skills/<slug>/`). External HP folders (`OpenDocumentTree`) sync incrementally via SHA-256 hash checks, while chat turns execute zero-roundtrip FTS4 + `IndonesianQueryExpander` + `HybridSearchScorer` pre-retrieval (max 2–3 ephemeral chunks) and support creating/appending skills via both native tool calling (`manage_skill`) and multiline block tags (`[SKILL_SAVE]...[/SKILL_SAVE]`).

**Tech Stack:** Kotlin 2.0.21, Jetpack Compose + Material 3, Room 2.6.1 (SQLite FTS4, KSP), `kotlinx.serialization-json`, Coroutines, Android SAF (`OpenDocumentTree` / `OpenDocument`), JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-04-dynamic-skill-reference-design.md`

## Global Constraints

- Android `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, JVM target 17.
- Preserve all 5 existing `assets/skills/*.md` built-in skills; `digital-twin-interviewer` must stay strictly exclusive to *Sesi Kenali Aku* (`isExclusive = true`).
- External HP folder (`EXTERNAL_SAF`) is read-only synced; references added in-app or by Rem are stored in `filesDir/skills/<slug>/references/` with `sourceOrigin = "INTERNAL"`.
- Reference files `.md` are always bound to a skill (`skillId`); no standalone skill-less global reference retrieval.
- Pre-retrieved reference chunks are strictly ephemeral (never written to `chat_messages`, `conversationTurns`, or `rollingSummary`).
- User-facing chat replies follow `BASE_SYSTEM_PROMPT`'s plain-text rule (no `**`, `*`, backticks, or `—`), whereas `manage_skill` / `[SKILL_SAVE]` payloads contain valid structured Markdown.
- Keep `README.md` and `android/README.md` synced with code changes.

## Review Focus

- `[SKILL_SAVE]{...}[/SKILL_SAVE]` payloads containing nested `[...]` (e.g., Markdown links or bracketed text) inside JSON must parse cleanly without breaking `SseTagParser.visibleTextDuringStream`'s trailing `[` guard or leaking JSON to UI.
- Revoked SAF permissions (`SecurityException`) or deleted external folders must never crash sync or wipe `INTERNAL` references (must promote/preserve an `INTERNAL` placeholder `SkillEntity` instead).
- Disabling a built-in skill in Setelan must prevent even hardcoded `RemSkillSelector` heuristics from activating it.
- Sticky `rem-skill-architect` in `ChatSessionEntity.activeSkillIdsJson` must release cleanly on successful `manage_skill` save, explicit cancel (`"batal"`), or clear module/topic switch so normal chat isn't hijacked.
- Pre-retrieved reference chunks injected into `RemPromptBuilder` must never leak into `ChatDao` messages, `conversationTurns`, or `MemoryClient` extraction/rolling summary.

---

### Task 1: Skill Markdown Frontmatter Parser & Micro-Chunker

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/skills/SkillMarkdownParser.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/skills/MarkdownReferenceChunker.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/skills/SkillMarkdownParserTest.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/skills/MarkdownReferenceChunkerTest.kt`

**Interfaces:**
- Produces:
  - `data class ParsedSkillMarkdown(val name: String, val description: String, val triggers: List<String>, val modules: List<String>, val hasFrontmatter: Boolean, val body: String, val rawMarkdown: String)`
  - `object SkillMarkdownParser { fun parse(rawMarkdown: String, fallbackSlug: String = ""): ParsedSkillMarkdown; fun buildRawMarkdown(slug: String, title: String, description: String, triggers: List<String>, modules: List<String>, body: String): String; fun slugify(input: String): String }`
  - `data class ReferenceChunkDraft(val sectionTitle: String, val chunkIndex: Int, val content: String, val charCount: Int)`
  - `object MarkdownReferenceChunker { fun chunk(rawMarkdown: String, fileName: String, maxChunkChars: Int = 1100): List<ReferenceChunkDraft> }`

- [ ] **Step 1: Write failing tests for `SkillMarkdownParser` and `MarkdownReferenceChunker`**

Write `SkillMarkdownParserTest.kt` asserting:
- Parses inline (`triggers: [copywriting, iklan]`, `modules: [ideku, kronik]`) and YAML bullet-list (`- copywriting`) frontmatter, plus standard `name` + `description` without `triggers`/`modules`.
- `hasFrontmatter == false` when no leading `---` block exists, preserving body untouched.
- `buildRawMarkdown(...)` round-trips cleanly back through `parse(...)`.
- `slugify("Strategi Copywriting & Ads!") == "strategi-copywriting-ads"`.

Write `MarkdownReferenceChunkerTest.kt` asserting:
- Splits `#` / `##` / `###` sections with breadcrumb `sectionTitle` (`H1 > H2 > H3`).
- Folds header-only stubs (`< 80` chars) into child breadcrumb rather than emitting empty chunks.
- Splits oversized sections (`> 1100` chars) along blank-line paragraph boundaries while keeping fenced ` ``` ` code blocks intact when under cap.

- [ ] **Step 2: Run unit tests (or verify compilation setup) to confirm expected failure before implementation**

Run (if JDK/Gradle available locally; otherwise note CI test target):
`gradle -p android :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.skills.SkillMarkdownParserTest" --tests "com.ecosystemku.assistant.data.skills.MarkdownReferenceChunkerTest"`
Expected: FAIL because `SkillMarkdownParser` and `MarkdownReferenceChunker` do not exist yet.

- [ ] **Step 3: Implement `SkillMarkdownParser.kt` and `MarkdownReferenceChunker.kt`**

- `SkillMarkdownParser`: normalize `\r\n` -> `\n`, extract `---` frontmatter block, parse scalar `name`/`description` (stripping surrounding quotes) and inline/list `triggers`/`modules`, normalize module keys lowercase, and strip frontmatter for `body`.
- `MarkdownReferenceChunker`: scan lines tracking fenced code block state (` ``` `), maintain a 3-level heading stack (`H1`, `H2`, `H3`), accumulate section text, fold empty/tiny `< 80`-char stubs into the next subheading, and split paragraphs cleanly to stay `<= maxChunkChars`.

- [ ] **Step 4: Run tests to verify pass**

Run: `gradle -p android :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.skills.SkillMarkdownParserTest" --tests "com.ecosystemku.assistant.data.skills.MarkdownReferenceChunkerTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/skills/SkillMarkdownParser.kt android/app/src/main/java/com/ecosystemku/assistant/data/skills/MarkdownReferenceChunker.kt android/app/src/test/java/com/ecosystemku/assistant/data/skills/SkillMarkdownParserTest.kt android/app/src/test/java/com/ecosystemku/assistant/data/skills/MarkdownReferenceChunkerTest.kt
git commit -m "feat(skills): add SKILL.md frontmatter parser and markdown micro-chunker"
```

---

### Task 2: Room v20 Schema, Entities, DAO, & Internal File Mirror Store

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/local/SkillEntities.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/local/SkillDao.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/skills/SkillFileStore.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/FtsEntities.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/ChatMessageEntity.kt:51-59`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/ChatDao.kt:80-95`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/AssistantDatabase.kt:10-55,580-615`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/skills/SkillFileStoreTest.kt`

**Interfaces:**
- Consumes: `SkillMarkdownParser`, `MarkdownReferenceChunker` (Task 1)
- Produces:
  - `SkillEntity`, `SkillReferenceChunkEntity`, `SkillReferenceFtsEntity`
  - `SkillDao` (`observeAllSkills()`, `getAllSkills()`, `getSkillById(id)`, `upsertSkill(...)`, `setSkillEnabled(id, enabled)`, `deleteSkillById(id)`, `getChunksForSkill(skillId)`, `getChunksBySkillAndOrigin(skillId, origin)`, `replaceFileChunks(...)`, `deleteChunksBySkillAndOrigin(...)`, `deleteFileChunks(...)`, `countChunksForSkills(skillIds)`, `searchReferenceChunksFts(matchQuery, limit)`, `rekeyExternalSkill(...)`)
  - `ChatSessionEntity.activeSkillIdsJson: String = "[]"` and `ChatDao.updateActiveSkills(id: Long, activeSkillIdsJson: String)`
  - `SkillFileStore(context: Context)` (`writeSkillMarkdown(slug, rawMarkdown)`, `writeReferenceFile(slug, fileName, content)`, `readSkillMarkdown(slug)`, `readReferenceFile(slug, fileName)`, `listSkillSlugs()`, `listReferenceFiles(slug)`, `deleteReferenceFile(slug, fileName)`, `deleteSkillDir(slug)`, `sha256(text)`, `safeFileName(raw)`)

- [ ] **Step 1: Write failing test for `SkillFileStoreTest.kt`**

Test slug/filename sanitization (preventing `../` traversal, forcing `.md`), writing/reading `SKILL.md` and `references/*.md` in a temp dir constructor overload `SkillFileStore(skillsRootDir: File)`, deleting reference files, and deterministic `sha256`.

- [ ] **Step 2: Implement `SkillEntities.kt`, `SkillReferenceFtsEntity` in `FtsEntities.kt`, `SkillDao.kt`, and `SkillFileStore.kt`**

- Ensure `SkillReferenceFtsEntity` matches `AssistantDatabase`'s FTS4 pattern (`@Fts4(contentEntity = SkillReferenceChunkEntity::class)` on `skillId`, `fileName`, `sectionTitle`, `content`).
- In `SkillDao`: include `@Transaction suspend fun replaceFileChunks(skillId: String, fileName: String, sourceOrigin: String, chunks: List<SkillReferenceChunkEntity>)` that deletes old chunks for `(skillId, fileName, sourceOrigin)` and inserts new ones, and `@Query` for `skill_reference_fts` JOIN `skill_reference_chunks`.

- [ ] **Step 3: Update `ChatMessageEntity.kt`, `ChatDao.kt`, and `AssistantDatabase.kt` (v19 → v20)**

- Add `val activeSkillIdsJson: String = "[]"` to `ChatSessionEntity`.
- Add `updateActiveSkills(id: Long, activeSkillIdsJson: String)` to `ChatDao`.
- Add `SkillEntity::class`, `SkillReferenceChunkEntity::class`, `SkillReferenceFtsEntity::class` to `@Database(entities = [...], version = 20)`.
- Add `abstract fun skillDao(): SkillDao`.
- Add `MIGRATION_19_20`:
  - `ALTER TABLE chat_sessions ADD COLUMN activeSkillIdsJson TEXT NOT NULL DEFAULT '[]'`
  - `CREATE TABLE IF NOT EXISTS skills (...)`
  - `CREATE TABLE IF NOT EXISTS skill_reference_chunks (...)` + index on `skillId`
  - `CREATE VIRTUAL TABLE IF NOT EXISTS skill_reference_fts USING FTS4(...)` + all 4 `room_fts_content_sync_skill_reference_fts_*` triggers (exact same pattern as `MIGRATION_17_18`).

- [ ] **Step 4: Run `SkillFileStoreTest`**

Run: `gradle -p android :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.skills.SkillFileStoreTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/local/ android/app/src/main/java/com/ecosystemku/assistant/data/skills/SkillFileStore.kt android/app/src/test/java/com/ecosystemku/assistant/data/skills/SkillFileStoreTest.kt
git commit -m "feat(db): add Room v20 skill entities, FTS4 reference index, and internal file store"
```

---

### Task 3: Built-in Skill Assets Update & Meta-Skill (`rem-skill-architect.md`)

**Files:**
- Create: `android/app/src/main/assets/skills/rem-skill-architect.md`
- Modify: `android/app/src/main/assets/skills/cucimoney-financial-advisor.md`
- Modify: `android/app/src/main/assets/skills/kronik-reflection-therapist.md`
- Modify: `android/app/src/main/assets/skills/ideku-execution-strategist.md`
- Modify: `android/app/src/main/assets/skills/weekly-life-review.md`
- Modify: `android/app/src/main/assets/skills/digital-twin-interviewer.md`

**Interfaces:**
- Produces:
  - 6 structured built-in `assets/skills/*.md` files with explicit `modules` (and `triggers` where applicable) frontmatter.

- [ ] **Step 1: Add `modules` (and `triggers`) frontmatter to the 5 existing built-in skills**

- `digital-twin-interviewer.md`: add `modules: [kg]` (remains `isExclusive = true` in registry).
- `cucimoney-financial-advisor.md`: add `modules: [cuci, ideku]`.
- `kronik-reflection-therapist.md`: add `modules: [kronik, kg]`.
- `ideku-execution-strategist.md`: add `modules: [ideku, dailyos, kg]`.
- `weekly-life-review.md`: add `modules: [kronik, linkku, cuci, ideku, dailyos, kg]`.

- [ ] **Step 2: Create `assets/skills/rem-skill-architect.md`**

Define the Meta-Skill with frontmatter (`name: rem-skill-architect`, `modules: [kg, ideku, kronik, linkku]`, `triggers: [buatkan skill, bikin skill, buat skill, tambah referensi skill, simpan ke referensi]`) and concise instructions covering:
1. Context-first grounding (read Otak Digital, Memori, IdeKu already in prompt).
2. 2–3 clarification turns using `[CHOICES:single|...]` / `[CHOICES:multi|...]` (first-person user perspective: goal/scope, output style/anti-rules, initial reference source).
3. Plain-text draft confirmation before saving (respecting no-markdown user chat rule).
4. Saving via `manage_skill` tool (or `[SKILL_SAVE]{...}[/SKILL_SAVE]` fallback) and supporting incremental feeding (`append_reference` from chat, `[SEARCH:kronik|...]`, or `read_url`).

- [ ] **Step 3: Commit**

```bash
git add android/app/src/main/assets/skills/
git commit -m "feat(skills): add modules frontmatter to built-in skills and add rem-skill-architect meta-skill"
```

---

### Task 4: Dynamic `RemSkillRegistry`, Multi-Turn `RemSkillSelector`, & `SkillReferenceRetriever`

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/skills/SkillReferenceRetriever.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/skills/RemSkillRegistry.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/skills/RemSkillRegistryTest.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/skills/SkillReferenceRetrieverTest.kt`

**Interfaces:**
- Consumes: `SkillDao`, `SkillEntity`, `SkillReferenceChunkEntity`, `SkillFileStore`, `SkillMarkdownParser`, `MarkdownReferenceChunker`, `IndonesianQueryExpander`, `HybridSearchScorer`
- Produces:
  - `data class ActiveRemSkill(val id: String, val title: String, val body: String, val modules: List<String> = emptyList())`
  - `data class RetrievedReferenceChunk(val skillId: String, val skillTitle: String, val fileName: String, val sectionTitle: String, val content: String, val score: Float)`
  - `RemSkillSelector.selectSkillsDynamic(userMessage: String, sessionTitle: String?, isKenaliAku: Boolean, sessionActiveSkillIds: List<String>, candidates: List<SkillEntity>, maxSkills: Int = 2): List<SkillEntity>` (while preserving `RemSkillSelector.selectSkillId` / `selectSkills` / `stripFrontmatter` backward compatibility)
  - `RemSkillRegistry(context: Context, skillDao: SkillDao, fileStore: SkillFileStore)`: `suspend fun ensureBuiltinsSeeded()`, `suspend fun syncInternalFilesToDb()`, `suspend fun resolveSkillsForTurn(userMessage: String, sessionTitle: String?, isKenaliAku: Boolean, sessionActiveSkillIds: List<String>, maxSkills: Int = 2, maxTotalChars: Int = 2600): List<ActiveRemSkill>`, `suspend fun saveInternalSkill(...)`, `suspend fun appendOrReplaceReference(...)`, `suspend fun forkSkillToInternal(sourceSkillId: String): SkillEntity?`
  - `SkillReferenceRetriever(skillDao: SkillDao)`: `suspend fun retrieveTopChunks(query: String, activeSkills: List<ActiveRemSkill>, maxChunks: Int = 3, maxTotalChars: Int = 1800): List<RetrievedReferenceChunk>`, plus pure helper `fun rankChunks(query: String, candidates: List<SkillReferenceChunkEntity>, skillTitles: Map<String, String>, maxChunks: Int = 3, maxTotalChars: Int = 1800): List<RetrievedReferenceChunk>` (unit-testable without Android Context!)

- [ ] **Step 1: Write failing tests in `RemSkillRegistryTest.kt` and `SkillReferenceRetrieverTest.kt`**

- Extend `RemSkillRegistryTest.kt`:
  - Existing tests keep passing.
  - New tests for `selectSkillsDynamic`:
    1. Respects `enabled = false` on built-in skills (disabled built-in does not trigger).
    2. Matches `EXTERNAL_SAF`/`INTERNAL` skill lacking `triggers` via `description` + `title` Indonesian token overlap.
    3. Multi-turn stickiness: `"rem-skill-architect"` stays locked across brief follow-up (`"ya simpan"`, `"opsi 2"`) until cancelled (`"batal"`); normal active skill stays sticky on brief follow-up (`"jelasin poin kedua"`) and switches when another skill triggers.
    4. Keeps `digital-twin-interviewer` exclusive in `isKenaliAku = true`.
- Write `SkillReferenceRetrieverTest.kt`:
  - Ranks Indonesian reference chunks accurately using `IndonesianQueryExpander` + `HybridSearchScorer` (with `sectionTitle` boost and `INTERNAL` shadowing `EXTERNAL_SAF` on duplicate `(skillId, fileName)`).
  - Enforces `maxChunks = 3` and `maxTotalChars = 1800`.

- [ ] **Step 2: Run tests to verify failure**

Run: `gradle -p android :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.skills.RemSkillRegistryTest" --tests "com.ecosystemku.assistant.data.skills.SkillReferenceRetrieverTest"`
Expected: FAIL.

- [ ] **Step 3: Implement `SkillReferenceRetriever.kt` and upgrade `RemSkillRegistry.kt`**

- Implement `SkillReferenceRetriever.rankChunks(...)` (filtering out shadowed `EXTERNAL_SAF` chunks whenever `(skillId, fileName)` has an `INTERNAL` counterpart, scoring with `HybridSearchScorer.scoreDocument` with `timestampMs = 0L` so reference docs do not suffer recency decay, plus sectionTitle match boost, enforcing threshold & char budget).
- Implement `RemSkillRegistry` with `ensureBuiltinsSeeded()` (preserves user's existing `enabled` flag on upgrades!), `syncInternalFilesToDb()` (used after restore/edit), `saveInternalSkill(...)`, `appendOrReplaceReference(...)` (auto-creates placeholder `INTERNAL` skill if missing, writes `.md` to `SkillFileStore`, chunks & updates FTS4), `forkSkillToInternal(...)`, and `resolveSkillsForTurn(...)`.

- [ ] **Step 4: Run tests to verify pass**

Run: `gradle -p android :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.skills.*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/skills/ android/app/src/test/java/com/ecosystemku/assistant/data/skills/
git commit -m "feat(skills): implement dynamic multi-turn skill registry and FTS4 reference retriever"
```

---

### Task 5: External HP Folder Incremental SAF Sync (`ExternalSkillSyncManager`)

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/skills/ExternalSkillSyncManager.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/skills/ExternalSkillReconcilerTest.kt`

**Interfaces:**
- Consumes: `SkillDao`, `SkillMarkdownParser`, `MarkdownReferenceChunker`, `SkillFileStore`
- Produces:
  - `data class ExternalSyncSummary(val ok: Boolean, val syncedSkills: Int, val indexedFiles: Int, val indexedChunks: Int, val message: String, val syncedAtMs: Long)`
  - `object ExternalSkillSlugResolver { fun resolveSlug(folderName: String, occupiedByBuiltinOrInternal: Set<String>): String }`
  - `class ExternalSkillSyncManager(context: Context, prefs: SharedPreferences, skillDao: SkillDao)` with `suspend fun syncIfConfigured(force: Boolean = false, minIntervalMs: Long = 30_000L): ExternalSyncSummary?`, `suspend fun linkAndSyncFolder(treeUri: Uri): ExternalSyncSummary`, `fun unlinkFolder()`, `fun getLinkedFolderSummary(): Pair<String?, Long>`

- [ ] **Step 1: Write failing tests in `ExternalSkillReconcilerTest.kt`**

Test pure reconciliation helpers:
- Slug collision: `cucimoney-financial-advisor` or an existing `INTERNAL` slug forces external folder to `ext-<slug>`.
- Incremental diff detection: matching `(fileHash, fileModifiedAt)` skips re-chunking; changed hash marks file dirty.
- Orphan prevention: removing an external skill that has `INTERNAL` reference chunks promotes `SkillEntity` to `sourceType = "INTERNAL"` instead of deleting it; external skill with zero `INTERNAL` chunks is removed.

- [ ] **Step 2: Run test to verify failure**

Run: `gradle -p android :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.skills.ExternalSkillReconcilerTest"`
Expected: FAIL.

- [ ] **Step 3: Implement `ExternalSkillSyncManager.kt`**

- Use `DocumentsContract` / `DocumentFile` (or `ContentResolver.query` via `DocumentsContract.buildChildDocumentsUriUsingTree`, matching Android's fast SAF directory traversal without heavy wrapper overhead — note `androidx.documentfile` is NOT in `libs.versions.toml`, so using `DocumentsContract` directly like `SupertonicModelManager.kt` avoids adding any new dependency!).
- Wrap SAF reads in `runCatching` catching `SecurityException` (if user revoked folder permission) and return a clear `ExternalSyncSummary(ok = false, ..., message = "Izin folder dicabut — pilih ulang folder")` without modifying `INTERNAL` data.

- [ ] **Step 4: Run test to verify pass**

Run: `gradle -p android :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.skills.ExternalSkillReconcilerTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/skills/ExternalSkillSyncManager.kt android/app/src/test/java/com/ecosystemku/assistant/data/skills/ExternalSkillReconcilerTest.kt
git commit -m "feat(skills): add incremental SAF folder sync manager without external dependencies"
```

---

### Task 6: Prompt Ordering, Module Pruning, & On-Demand `skills` Search

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/LocalArchiveSearchEngine.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt:100-108`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilderSkillTest.kt`

**Interfaces:**
- Consumes: `RemSkillRegistry`, `SkillReferenceRetriever`, `ChatDao`
- Produces:
  - `PromptBuildRequest.activeSkillsOverride: List<ActiveRemSkill>?` and `PromptBuildRequest.retrievedChunksOverride: List<RetrievedReferenceChunk>?` (optional overrides for deterministic unit testing and orchestrator reuse)
  - `LocalArchiveSearchEngine.search(scope = "skills", ...)`
  - `RemChatOrchestrator` updates `ChatSessionEntity.activeSkillIdsJson` per turn and ensures retrieved chunks remain strictly in `systemPrompt`.

- [ ] **Step 1: Write failing tests in `RemPromptBuilderSkillTest.kt`**

Test pure prompt assembly helpers extracted/exposed in `RemPromptBuilder`:
- Static prefix ordering: `BASE_SYSTEM_PROMPT` + `## Panduan Keahlian Aktif` appear BEFORE `## Konteks Waktu Saat Ini`.
- Selective module pruning: when an active skill declares `modules = listOf("ideku")` and user message doesn't mention CuciMoney/Kronik/DailyOS/LinkKu, those other modules render as 1-line summaries while `IdeKu` renders in full; when `modules = listOf("none")`, all 5 productivity modules collapse to 1-line summaries.
- Ephemeral chunks section (`## Referensi Keahlian Relevan (Sementara)`) renders top chunks in prompt string without touching any `ChatMessageEntity`.

- [ ] **Step 2: Run test to verify failure**

Run: `gradle -p android :app:testDebugUnitTest --tests "com.ecosystemku.assistant.domain.asisten.RemPromptBuilderSkillTest"`
Expected: FAIL.

- [ ] **Step 3: Update `RemPromptBuilder.kt`, `LocalArchiveSearchEngine.kt`, `ToolCallingModels.kt`, and `RemChatOrchestrator.kt`**

- In `RemPromptBuilder`:
  - Resolve `activeSkills` (when `req.skillsEnabled`) at the top, right after `activeSession`, and run `skillReferenceRetriever.retrieveTopChunks(currentUserText, activeSkills)`.
  - Place `## Panduan Keahlian Aktif` immediately after `BASE_SYSTEM_PROMPT` (+ `NATIVE_TOOL_ADDENDUM` / `CALL_MODE_ADDENDUM`), BEFORE `## Konteks Waktu Saat Ini`.
  - Merge `activeSkills.flatMap { it.modules }` into `focusedDomains` and enable `useSelectiveBudget` if any active skill declared explicit `modules` (including `"none"`) and no weekly review / `"semua modul"` override is active.
  - Append `## Referensi Keahlian Relevan (Sementara)` near the end of the prompt (before `Hasil Pencarian Arsip Lokal`).
  - Document `[SEARCH:skills|kata_kunci]` in `BASE_SYSTEM_PROMPT`'s `search_archive` section.
- In `LocalArchiveSearchEngine` & `ToolCallingModels.kt`: add `"skills"` scope to `search_archive` and support `skill=<slug>;q=<query>` or free query over `SkillReferenceRetriever` / `SkillDao`.
- In `RemChatOrchestrator.streamReply`: persist resolved `activeSkillIdsJson` on `chatDao.updateActiveSkills(sessionId, ...)` (and verify retrieved chunks are never written to `chat_messages`).

- [ ] **Step 4: Run tests to verify pass**

Run: `gradle -p android :app:testDebugUnitTest --tests "com.ecosystemku.assistant.domain.asisten.RemPromptBuilderSkillTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/LocalArchiveSearchEngine.kt android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilderSkillTest.kt
git commit -m "feat(prompt): reorder prompt for prefix caching, add ephemeral pre-retrieval, and prune unrelated modules"
```

---

### Task 7: Meta-Skill Action Protocol (`manage_skill`, `[SKILL_SAVE]`, & `RemActionDispatcher`)

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallMapper.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemActionDispatcher.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt` (document `manage_skill` / `[SKILL_SAVE]` in prompt)
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/network/SseTagParserSkillTest.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/network/ToolCallMapperSkillTest.kt`

**Interfaces:**
- Consumes: `RemSkillRegistry` (Task 4)
- Produces:
  - `SseTagParser.SkillChatAction` (`CreateOrUpdateSkill`, `AppendOrReplaceReference`)
  - `ParsedFinal.skillActions: List<SkillChatAction>`
  - `RemToolDefinitions` entry `"manage_skill"`
  - `ToolCallMapper` mapping for `"manage_skill"`
  - `RemActionDispatcher` execution returning `executedSummaries` + clearing `rem-skill-architect` session lock on save.

- [ ] **Step 1: Write failing tests in `SseTagParserSkillTest.kt` and `ToolCallMapperSkillTest.kt`**

- `SseTagParserSkillTest.kt`:
  - `visibleTextDuringStream` hides partial `[SKILL_SAVE]{"action":"create_skill"` while streaming and hides full `[SKILL_SAVE]{...}[/SKILL_SAVE]` blocks containing nested `[...]` Markdown links and newlines.
  - `parseFinal` extracts `SkillChatAction` cleanly while preserving surrounding plain-text reply and `[EXPR:smile]`.
- `ToolCallMapperSkillTest.kt`:
  - Maps `manage_skill` JSON arguments (`create_skill`, `update_skill`, `append_reference`, `replace_reference`) into `MappedToolCalls.skillActions`.

- [ ] **Step 2: Run tests to verify failure**

Run: `gradle -p android :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.SseTagParserSkillTest" --tests "com.ecosystemku.assistant.data.network.ToolCallMapperSkillTest"`
Expected: FAIL.

- [ ] **Step 3: Implement `manage_skill`, `[SKILL_SAVE]` parsing, and `RemActionDispatcher` execution**

- Add `SKILL_SAVE_REGEX = Regex("""\[SKILL_SAVE][\s\S]*?(\[/SKILL_SAVE]|$)""", RegexOption.IGNORE_CASE)` to `SseTagParser` (handle `[SKILL_SAVE` safely in `visibleTextDuringStream` before the trailing `[` guard so nested brackets inside `[SKILL_SAVE]` never leak).
- Add `SkillChatAction` + JSON deserialization into `SseTagParser.parseFinal` and `hasAnyWriteAction()`.
- Add `manage_skill` tool definition in `ToolCallingModels.kt` and mapper in `ToolCallMapper.kt`.
- Wire `RemSkillRegistry` into `RemActionDispatcher`: execute `create_skill`, `update_skill` (auto-forking if targeting `BUILTIN`/`EXTERNAL_SAF`), `append_reference`, `replace_reference`, and trigger `chatDao.updateActiveSkills` to release `"rem-skill-architect"` lock on completion.

- [ ] **Step 4: Run tests to verify pass**

Run: `gradle -p android :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/network/ android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/ android/app/src/test/java/com/ecosystemku/assistant/data/network/
git commit -m "feat(skills): add manage_skill tool, [SKILL_SAVE] block tag parser, and action dispatcher"
```

---

### Task 8: `SetelanScreen` "Keahlian & Referensi" Sub-Page, `AsistenViewModel`, & `MainActivity` Wiring

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanSkillsPage.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`

**Interfaces:**
- Consumes: `RemSkillRegistry`, `ExternalSkillSyncManager`, `SkillDao`, `SkillFileStore`
- Produces:
  - `SkillUiItem(val id: String, val title: String, val description: String, val sourceType: String, val enabled: Boolean, val isExclusive: Boolean, val triggers: List<String>, val modules: List<String>, val rawMarkdown: String, val body: String, val refFileCount: Int, val refChunkCount: Int)`
  - `SkillReferenceFileUiItem(val fileName: String, val sourceOrigin: String, val chunkCount: Int, val content: String, val isShadowed: Boolean)`
  - `AsistenViewModel`: `startSkillCreatorSession()`, `linkSkillFolder(uri)`, `syncExternalSkillsNow()`, `unlinkSkillFolder()`, `toggleSkillEnabled(id, enabled)`, `saveManualSkill(...)`, `importSingleMarkdownFile(uri, targetSkillId?)`, `saveInternalReferenceFile(...)`, `deleteInternalSkill(id)`, `deleteInternalReferenceFile(skillId, fileName)`, `forkSkillToInternal(id)`
  - `SetelanSubPage.KEAHLIAN_REFERENSI` in `SetelanScreen.kt` delegating UI rendering to `SetelanSkillsPage.kt`.

- [ ] **Step 1: Add Skill UI state & actions in `AsistenViewModel.kt`**

- Observe `skillDao.observeAllSkills()` + chunk counts into `AsistenUiState` (`skills`, `linkedSkillFolderName`, `lastSkillSyncLabel`, `isSyncingSkills`).
- Run `skillRegistry.ensureBuiltinsSeeded()` and throttled `externalSkillSyncManager.syncIfConfigured()` during init/startup on `Dispatchers.IO`.
- Implement `startSkillCreatorSession()` (creates session `"Buat Skill Baru"` with `activeSkillIdsJson = """["rem-skill-architect"]"""` and sends starter prompt) and all CRUD/import actions.

- [ ] **Step 2: Create `SetelanSkillsPage.kt` and integrate into `SetelanScreen.kt` & `MainActivity.kt`**

- Add `SetelanSubPage.KEAHLIAN_REFERENSI` card in `SetelanScreen` Hub (with active skill + reference count badge).
- Build `SetelanSkillsPage.kt`:
  - Global `skillsEnabled` switch.
  - External folder card: `"Pilih Folder Skill"` (`OpenDocumentTree`), linked folder path/name + sync timestamp + `"Sinkronkan Sekarang"` + unlink option.
  - Action row: **"+ Buat Skill dengan Rem"** (calls `onStartSkillCreator()`, which closes Setelan / switches to Tab 0 `Asisten`), **"+ Buat Manual"**, and **"Impor .md"** (`OpenDocument`, detecting `SKILL.md` frontmatter vs showing *"Pasang ke Skill mana?"* dialog).
  - Skill list cards with source badge (`Bawaan`, `Folder HP`, `Buatan Sendiri`), module chips, ref/chunk counts, per-skill switch, and **Detail/Editor Modal** (`Instruksi` tab + `Referensi` tab with inline lightweight editor, fork-to-internal for `BUILTIN`/`EXTERNAL_SAF`, and add/import/edit/delete `.md` references).
- Wire callbacks in `MainActivity.kt` (including switching active bottom-nav tab to Asisten when `onStartSkillCreator()` runs).

- [ ] **Step 3: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanSkillsPage.kt android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt
git commit -m "feat(ui): add Keahlian & Referensi settings page, skill editor, and Rem skill creator CTA"
```

---

### Task 9: Backup/Restore (`EcosystemBackupRepository`) & Documentation Sync

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/backup/EcosystemBackupRepository.kt`
- Modify: `README.md`
- Modify: `android/README.md`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/backup/EcosystemSkillBackupTest.kt`

**Interfaces:**
- Consumes: `SkillFileStore`, `SkillDao`, `RemSkillRegistry`
- Produces:
  - `skills_meta.json` + `assistant/skills/<slug>/SKILL.md` & `assistant/skills/<slug>/references/<file>.md` inside ZIP v3 & Google Drive backups.
  - `activeSkillIdsJson` preserved in `AsistenBackupSessionDto`.

- [ ] **Step 1: Write failing test in `EcosystemSkillBackupTest.kt`**

Test pure ZIP/codec helper for packing/unpacking `skills_meta.json` + `assistant/skills/...` entries, verifying that:
- Internal skills and internal reference files survive round-trip export/import.
- Restoring `assistant/skills/<ext-slug>/references/notes.md` without a `SKILL.md` creates/promotes a placeholder `INTERNAL` `SkillEntity` so references are never orphaned.

- [ ] **Step 2: Update `EcosystemBackupRepository.kt`**

- Add `val activeSkillIdsJson: String = "[]"` to `AsistenBackupSessionDto` and map it on export/import.
- Export `skills_meta.json` (`enabled` states + internal skill metadata) and all files in `SkillFileStore` under `assistant/skills/...`.
- On import (`replaceAll` or merge): unpack `assistant/skills/...` to `SkillFileStore`, restore `enabled` preferences, promote any reference-only directories to placeholder `INTERNAL` skills, and trigger `RemSkillRegistry.syncInternalFilesToDb()` so restored skills & FTS4 chunks are immediately ready.

- [ ] **Step 3: Sync `README.md` and `android/README.md` and run all unit tests**

- Update `README.md` and `android/README.md` documenting Room v20 (`skills`, `skill_reference_chunks`, `skill_reference_fts`), `Keahlian & Referensi`, SAF incremental sync, Meta-Skill, and ZIP/Drive skill backup.
- Run full unit test suite (if Gradle/SDK available locally; otherwise verify syntax/CI compatibility):
  `gradle -p android :app:testDebugUnitTest --no-daemon --stacktrace`

- [ ] **Step 4: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/backup/EcosystemBackupRepository.kt android/app/src/test/java/com/ecosystemku/assistant/data/backup/EcosystemSkillBackupTest.kt README.md android/README.md
git commit -m "feat(backup): include internal skills, references, and session skills in ZIP/Drive backup and sync docs"
```

---

## Self-Review Summary

- **Spec coverage check:**
  - Section 1 (3 sources, `SKILL.md` + `references/*.md`): Tasks 1, 2, 3, 4, 5.
  - Section 2 (No mandatory ZIP, SAF folder incremental sync, in-app single `.md` import & editor): Tasks 5, 8.
  - Section 3 (Meta-Skill `rem-skill-architect`, 2–3 turn `[CHOICES]`, `manage_skill` / `[SKILL_SAVE]`, incremental feeding): Tasks 3, 4, 7.
  - Section 4 (Micro-chunking, FTS4 + IndonesianQueryExpander pre-retrieval, `[SEARCH:skills|...]`, ephemeral guarantee, cache-friendly prompt ordering, module pruning): Tasks 1, 4, 6.
  - Section 5 (Setelan "Keahlian & Referensi" + ZIP/Drive Backup & Restore): Tasks 8, 9.
  - Section 6 (Automated tests for chunking, frontmatter, Indonesian retrieval, chat save/append, and non-persistence to chat history): Tasks 1, 2, 4, 5, 6, 7, 9.
- **Type consistency:** `SkillEntity`, `SkillReferenceChunkEntity`, `SkillReferenceFtsEntity`, `ActiveRemSkill`, `RetrievedReferenceChunk`, `SkillFileStore`, `SkillMarkdownParser`, `MarkdownReferenceChunker`, `RemSkillRegistry`, `ExternalSkillSyncManager`, `manage_skill`, and `[SKILL_SAVE]` match across all tasks.
