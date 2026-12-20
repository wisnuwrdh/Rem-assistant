# Custom Live2D Costumes (ZIP Import & Backup) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the hardcoded 2-costume (`maid`/`swimsuit`) Live2D setup in Rem-assistant with dynamic in-app ZIP costume import from Rem Costume Studio, SHA-256 base-asset deduplication, motion/group inheritance from `rem/Character.model3.json`, management UI (select/rename/delete), and opt-in Ecosystem ZIP v3 & Cloud Backup integration.

**Architecture:** Store imported costumes in `filesDir/costumes/<id>/` with an `index.json` registry (`CostumeStore`), rewrite each costume's `Character.model3.json` to reuse `rem`'s named `Motions`/`Groups` and deduplicated `rem_swimsuit`/`rem` `texture_00.png` and `Character.physics3.json`, serve them through `WebViewAssetLoader` at `/costumes/`, and pack/unpack them via streaming `CostumeBackupCodec` inside `EcosystemBackupRepository` (mirroring `SkillBackupCodec`).

**Tech Stack:** Kotlin 2.0.21, Jetpack Compose (Material 3), `kotlinx.serialization`, AndroidX WebKit (`WebViewAssetLoader`), PixiJS + `pixi-live2d-display` (Cubism 4), JUnit 4 (JVM unit tests under `android/app/src/test/`).

**Spec:** `docs/superpowers/specs/2026-12-20-custom-costumes-design.md`

## Global Constraints

- Base model motions & groups (`EyeBlink`, `LipSync`) MUST always be inherited from `assets/live2d/characters/rem/Character.model3.json` — never use raw `FileReferences.Motions[""]` from exported Rem Costume Studio ZIPs.
- Built-in costumes `"maid"` and `"swimsuit"` are reserved and cannot be overwritten, renamed, or deleted.
- Deduplication compares SHA-256 against `rem_swimsuit` first (`texture_00.png` = `62b1614017eee471612228c922967c54d12086d0740a8c80f8a2b8b29723c3a9`, `Character.physics3.json` = `d8e969dfd47f35e16a34993bc8fd324328fef0554cf82db3d739b8069a99d40d`), then `rem`, falling back to copying locally.
- `WebViewAssetLoader` serves internal costumes under `/costumes/` on `https://appassets.androidplatform.net`; `allowFileAccess` and `allowContentAccess` stay `false`.
- Zip extraction rejects Zip-Slip (`..` or canonical path escape) and enforces decompression limits (`25 MB` per entry, `100 MB` per costume ZIP).
- `resetAssistantData()` and `resetAllEcosystemData()` MUST preserve `filesDir/costumes/` and `asisten_rem_costume` (matching `stage_wallpaper`).
- Restoring an Ecosystem ZIP backup with `replaceAll = true` MUST NOT wipe local costumes when the ZIP contains neither `costumes_meta.json` nor any `assistant/costumes/` entry.
- `asisten_backup_include_costumes_manual` defaults to `true`; `asisten_backup_include_costumes_cloud` defaults to `false` and is shared by both `backupToCloudNow()` and `CloudBackupWorker.doWork()`.
- Permanent asset load errors emit `costume_load_failed:<id>:<reason>` and fall back + persist `"maid"`; transient errors (`webgl_context_lost_on_init`, `renderer_gone`) MUST NOT overwrite `asisten_rem_costume`.

## Review Focus

1. **Corrupt or non-standard `Character.model3.json` in an imported ZIP (e.g., Windows `\` separators, missing `FileReferences.Textures` array, or `textures/texture_01.png` flattened to ZIP root):** importer should normalize separators, fall back to discovering `textures/texture_*.png` (or flattened `texture_*.png` matching referenced basename), and return a clear `Result.failure` instead of crashing or creating a half-written costume folder (pinned in Task 1).
2. **Oversized/zip-bomb entry or malicious entry path inside costume ZIP or backup ZIP (`../evil`, absolute `/etc/...`, or entry expanding past 25 MB):** extraction must reject the entry cleanly, delete any `.tmp_*` staging directory, and leave existing costumes untouched (pinned in Task 1 & Task 2).
3. **Re-importing a costume whose `displayName` contains Indonesian/special characters, spaces, or duplicates (`"Maid"`, `"Rem Baju Tidur!!!"`, or importing the same ZIP twice):** `safeSlug` must stay strictly `[a-z0-9_]+` (max 40 chars), never equal `"maid"`/`"swimsuit"`, and append `_2`, `_3`, ... on collision without clobbering the earlier import (pinned in Task 1).
4. **Restoring an Ecosystem ZIP backup whose `costumes_meta.json` references a `baseTextureSource` or `activeCostumeId` whose folder is missing in the archive:** `unpackCostumeFiles` must skip orphan metadata or fall back safely to `"maid"` on `replaceAll = true`, and preserve the user's current active costume on `Merge` (`replaceAll = false`) (pinned in Task 2 & Task 3).
5. **Runtime load failure caused by a transient WebGL hiccup (`webgl_context_lost_on_init`) vs a genuinely broken `.moc3`/missing file:** transient errors must preserve `asisten_rem_costume` so the user doesn't silently lose their costume after low-memory pressure, while permanent errors must fall back and persist `"maid"` to avoid a cold-start failure loop (pinned in Task 4 & Task 5).

---

### Task 1: Costume Data Models, SHA-256 Deduplication & `CostumeStore`

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/live2d/CostumeModels.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/live2d/CostumeStore.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/live2d/CostumeStoreTest.kt`

**Interfaces:**
- Consumes: `assets/live2d/characters/rem/Character.model3.json` (plus SHA-256 digests of `rem_swimsuit` and `rem` `texture_00.png` and `Character.physics3.json`) via a `CostumeBaseAssetsProvider` interface so JVM unit tests run without Android `AssetManager`.
- Produces:
  - `data class CustomCostumeRecord(val id: String, val displayName: String, val importedAtMs: Long, val sizeBytes: Long, val textureCount: Int, val baseTextureSource: String, val physicsSource: String)` (`@Serializable`)
  - `data class CostumeIndexDto(val version: Int = 1, val costumes: List<CustomCostumeRecord> = emptyList())` (`@Serializable`)
  - `data class CostumeOption(val id: String, val displayName: String, val isBuiltIn: Boolean, val modelUrl: String, val sizeBytes: Long = 0L, val importedAtMs: Long = 0L)`
  - `interface CostumeBaseAssetsProvider { fun readTemplateModel3Json(): String; fun readBaseAssetBytes(baseName: String, relativePath: String): ByteArray? }`
  - `class AndroidCostumeBaseAssetsProvider(private val context: Context) : CostumeBaseAssetsProvider`
  - `class CostumeStore(private val rootDir: File, private val baseAssets: CostumeBaseAssetsProvider)` with:
    - `fun listCostumeRecords(): List<CustomCostumeRecord>`
    - `fun listCostumeOptions(): List<CostumeOption>` (built-ins `maid` & `swimsuit` first, then custom sorted by `importedAtMs` ascending)
    - `fun totalCustomBytes(): Long`
    - `fun costumeDir(id: String): File`
    - `fun saveIndex(records: List<CustomCostumeRecord>)`
    - `fun importCostumeZip(zipInput: InputStream, suggestedFileName: String? = null, nowMs: Long = System.currentTimeMillis()): Result<CustomCostumeRecord>`
    - `fun renameCostume(id: String, newName: String): Result<CustomCostumeRecord>`
    - `fun deleteCostume(id: String): Result<Unit>`
    - `fun deleteAllCustom()` (for `CostumeBackupCodec` `replaceAll` only — NOT called by Reset Data)
    - `fun cleanupOrphanTempDirs()`
    - `fun safeCostumeId(raw: String): String`
    - `fun deriveDisplayName(fileName: String?): String`

- [ ] **Step 1: Write failing unit tests in `CostumeStoreTest.kt`**

Cover:
1. `deriveDisplayNameAndSafeIdNormalizeAndReserveBuiltIns`: `"rem_baju_tidur_costume.zip"` → `"Baju Tidur"`, `"maid"`/`"swimsuit"` → non-reserved slug (`"maid_2"` / `"swimsuit_2"`), special chars `"Rem Baju Tidur!!!"` → `"rem_baju_tidur"`, max length 40.
2. `importValidZipDeduplicatesSwimsuitBaseAndRewritesModel3Json`: builds an in-memory ZIP with `Character.moc3`, `textures/texture_00.png` (matching fake `rem_swimsuit` bytes), `textures/texture_01.png`, `Character.physics3.json` (matching fake `rem_swimsuit` bytes), `motions/00_Wait_01.motion3.json`, and `Character.model3.json` with `Motions[""]`. Asserts:
   - `record.baseTextureSource == "rem_swimsuit"`, `record.physicsSource == "rem_swimsuit"`, `record.textureCount == 2`.
   - `<id>/textures/texture_00.png`, `<id>/Character.physics3.json`, and `<id>/motions/` do NOT exist.
   - `<id>/Character.moc3` and `<id>/textures/texture_01.png` DO exist.
   - Rewritten `<id>/Character.model3.json` contains `../../assets/live2d/characters/rem_swimsuit/textures/texture_00.png`, `textures/texture_01.png`, `../../assets/live2d/characters/rem_swimsuit/Character.physics3.json`, named `Motions` (`idle`, `wave`, `explain`) rewritten with `../../assets/live2d/characters/rem/`, and `Groups` (`EyeBlink`, `LipSync`).
3. `importNonMatchingBaseCopiesTextureAndPhysicsLocally`: when `texture_00.png` and `Character.physics3.json` differ from both `rem_swimsuit` and `rem`, asserts `baseTextureSource == "local"`, `physicsSource == "local"`, and both files exist in `<id>/`.
4. `importSubfolderWrappedZipAndDuplicateImportGenerateUniqueIds`: ZIP wrapped 2 levels deep (`export/rem_dress/Character.model3.json`) succeeds; importing twice yields `dress` and `dress_2` without clobbering the first.
5. `importHandlesBackslashesFlattenedTextureAndRejectsZipSlipOrOversizeOrMissingMoc`: Windows `\` separators and flattened `texture_01.png` work; `../../evil.txt`, missing `.moc3`, or missing `Textures` return `Result.failure` and leave no `.tmp_*` dir or orphan `index.json` entry.
6. `renameAndDeleteEnforceBuiltInProtection`: renaming/deleting `"maid"` or `"swimsuit"` fails; renaming custom trims/caps at 40 chars and preserves `id`; deleting custom removes folder and index entry.
7. `cleanupOrphanTempDirsRemovesOnlyTmpDirectories`: removes `.tmp_abc` while keeping valid `<id>/` folders and `index.json`.

- [ ] **Step 2: Run tests to verify failure**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.live2d.CostumeStoreTest"` (from `android/`)
Expected: FAIL with unresolved references (`CostumeStore`, `CustomCostumeRecord`, etc.).

- [ ] **Step 3: Implement `CostumeModels.kt` and `CostumeStore.kt`**

Key implementation details:
- Use `AtomicFile` or temp-file + `renameTo` when updating `index.json`, and stage extraction inside `rootDir/.tmp_<uuid>` before `renameTo(costumeDir(id))`.
- Reject entries with `..`, leading `/`, or exceeding `25L * 1024 * 1024` bytes per entry or `100L * 1024 * 1024` total uncompressed bytes.
- Support subfolder discovery up to depth 3 by locating `*.model3.json` paired with its referenced `.moc3` (falling back to any `.moc3` in that dir).
- Build `Character.model3.json` using `org.json` or `kotlinx.serialization.json` (`JsonObject`/`JsonArray`) preserving exact `Motions` & `Groups` from `baseAssets.readTemplateModel3Json()` while prefixing every motion `File` path with `../../assets/live2d/characters/rem/`.
- Compute `sizeBytes` by summing lengths of files inside `costumeDir(id)` after commit.

- [ ] **Step 4: Run tests to verify pass**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.live2d.CostumeStoreTest"`
Expected: PASS (all 7 tests green).

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/live2d/CostumeModels.kt \
        android/app/src/main/java/com/ecosystemku/assistant/live2d/CostumeStore.kt \
        android/app/src/test/java/com/ecosystemku/assistant/live2d/CostumeStoreTest.kt
git commit -m "feat(live2d): add CostumeStore with ZIP import, SHA-256 dedup, and model3 rewriting"
```

---

### Task 2: `CostumeBackupCodec` (Streaming Pack/Unpack)

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/backup/CostumeBackupCodec.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/backup/CostumeBackupCodecTest.kt`

**Interfaces:**
- Consumes: `CostumeStore`, `CustomCostumeRecord`, `costumeDir(id)`, `listCostumeRecords()`, `saveIndex(...)`, `deleteAllCustom()`, `safeCostumeId(...)`.
- Produces:
  - `data class CostumesBackupMetaDto(val version: Int = 1, val activeCostumeId: String = "maid", val costumes: List<CustomCostumeRecord> = emptyList())` (`@Serializable`)
  - `data class CostumeUnpackResult(val restoredCount: Int, val hasPayload: Boolean, val nextActiveCostumeId: String?)`
  - `object CostumeBackupCodec`:
    - `const val COSTUME_ZIP_PREFIX = "assistant/costumes/"`
    - `const val COSTUME_META_FILENAME = "costumes_meta.json"`
    - `fun encodeMeta(meta: CostumesBackupMetaDto): String`
    - `fun decodeMeta(raw: String): CostumesBackupMetaDto?`
    - `fun packCostumeFiles(store: CostumeStore, zos: ZipOutputStream)` (streams each file with an `8 KB` buffer directly to `zos`)
    - `fun isAllowedRelativeFile(segments: List<String>): Boolean` (allows only `Character.moc3`, `Character.model3.json`, `Character.physics3.json`, or `textures/*.png`)
    - `fun unpackCostumeFiles(stagedCostumesDir: File?, meta: CostumesBackupMetaDto?, store: CostumeStore, currentActiveCostumeId: String, replaceAll: Boolean): CostumeUnpackResult`

- [ ] **Step 1: Write failing unit tests in `CostumeBackupCodecTest.kt`**

Cover:
1. `packAndUnpackRoundtripReplaceAll`: packs 2 costumes + `activeCostumeId = "wedding_dress"`, wipes target store, unpacks with `replaceAll = true`; asserts both folders, files, `index.json`, and `nextActiveCostumeId == "wedding_dress"`.
2. `replaceAllWithoutCostumePayloadPreservesLocalCostumes`: when `stagedCostumesDir` is empty/null AND `meta == null`, `replaceAll = true` returns `hasPayload = false`, leaves existing local costumes intact, and keeps `nextActiveCostumeId = null`.
3. `mergeSkipsExistingIdsAddsNewAndKeepsCurrentActiveCostume`: local has `baju_tidur` (active); backup has `baju_tidur` + `wedding_dress` (`activeCostumeId = "wedding_dress"`). With `replaceAll = false`, keeps local `baju_tidur`, adds `wedding_dress`, and returns `nextActiveCostumeId = null` (or keeps `"baju_tidur"`).
4. `mergeFallsBackToMetaActiveWhenCurrentActiveMissing`: when `currentActiveCostumeId` is neither built-in nor in merged records, `nextActiveCostumeId` falls back to `meta.activeCostumeId` if present, else `"maid"`.
5. `replaceAllWithMissingActiveFolderFallsBackToMaid`: `meta.activeCostumeId = "ghost"` (no folder extracted) yields `nextActiveCostumeId = "maid"` and skips orphan record from `index.json`.
6. `rejectsDisallowedFilesAndPathTraversal`: `assistant/costumes/../evil`, `assistant/costumes/baju/shell.sh`, and reserved IDs `maid`/`swimsuit` are ignored and never written.

- [ ] **Step 2: Run tests to verify failure**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.backup.CostumeBackupCodecTest"`
Expected: FAIL with unresolved references.

- [ ] **Step 3: Implement `CostumeBackupCodec.kt`**

- Stream file bytes in `packCostumeFiles` via `file.inputStream().use { it.copyTo(zos, 8192) }`.
- In `unpackCostumeFiles`, only consider `hasPayload = meta != null || hasExtractedEntry`. Ignore any `costumeId` resolving to `"maid"`, `"swimsuit"`, or containing invalid segments; only commit records whose `Character.moc3` and `Character.model3.json` actually exist on disk.

- [ ] **Step 4: Run tests to verify pass**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.backup.CostumeBackupCodecTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/backup/CostumeBackupCodec.kt \
        android/app/src/test/java/com/ecosystemku/assistant/data/backup/CostumeBackupCodecTest.kt
git commit -m "feat(backup): add streaming CostumeBackupCodec for Ecosystem ZIP v3"
```

---

### Task 3: Wire Costumes into `EcosystemBackupRepository`, `CloudBackupWorker`, & `AsistenCloudBackupDelegate`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/backup/EcosystemBackupRepository.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/cloud/CloudBackupWorker.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenCloudBackupDelegate.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/backup/EcosystemCostumeBackupTest.kt`

**Interfaces:**
- Consumes: `CostumeStore`, `AndroidCostumeBaseAssetsProvider`, `CostumeBackupCodec`, `CostumesBackupMetaDto`.
- Produces:
  - Pref keys (constants in a shared place, e.g. `CostumePrefsKeys` in `CostumeModels.kt` or `CloudBackupPrefsKeys`):
    - `PREF_INCLUDE_COSTUMES_MANUAL = "asisten_backup_include_costumes_manual"` (default `true`)
    - `PREF_INCLUDE_COSTUMES_CLOUD = "asisten_backup_include_costumes_cloud"` (default `false`)
  - `EcosystemBackupRepository.buildEcosystemZipBytes(updateLocalStamp: Boolean = true, includeCostumes: Boolean = false): ByteArray`
  - `AsistenCloudBackupDelegate` gains `private val onSyncCostumesAfterImport: suspend () -> Unit = {}` (with `buildEcosystemZipBytes()` reading `PREF_INCLUDE_COSTUMES_MANUAL`, and `backupToCloudNow()` reading `PREF_INCLUDE_COSTUMES_CLOUD`).
  - `CloudBackupWorker.doWork()` reads `PREF_INCLUDE_COSTUMES_CLOUD` (default `false`) and passes `includeCostumes` to `buildEcosystemZipBytes`.
  - During `importEcosystemZipBytes`, entries starting with `CostumeBackupCodec.COSTUME_ZIP_PREFIX` are streamed directly into a temp dir under `appContext.cacheDir` (never held in a `Map<String, ByteArray>`), validated against Zip-Slip and `25 MB` entry / `100 MB` total caps, unpacked via `CostumeBackupCodec.unpackCostumeFiles(...)`, and the temp dir is deleted in `finally`. Updates `asisten_rem_costume` when `unpackResult.nextActiveCostumeId != null`, and increments `restoredModules` when `unpackResult.restoredCount > 0`.

- [ ] **Step 1: Write failing integration-style JVM test in `EcosystemCostumeBackupTest.kt`**

Extract/test a pure helper `extractStagedCostumeEntry(entryName, zis, stagingRoot, remainingBudget)` + `resolveRestoredActiveCostume(...)` (or call `CostumeBackupCodec` directly with a real ZIP stream) asserting:
1. Streaming extraction writes valid `assistant/costumes/<id>/Character.moc3` and `textures/texture_01.png` to `stagingRoot` without buffering all entries in memory.
2. Entry escaping `stagingRoot` (`assistant/costumes/../../evil.txt`) or exceeding per-entry cap is rejected safely.
3. `nextActiveCostumeId` update logic respects `replaceAll = true` vs `Merge` (`replaceAll = false`) and preserves local costumes when backup omits `costumes_meta.json` and `assistant/costumes/`.

- [ ] **Step 2: Run test to verify failure**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.backup.EcosystemCostumeBackupTest"`
Expected: FAIL.

- [ ] **Step 3: Update `EcosystemBackupRepository.kt`, `CloudBackupWorker.kt`, and `AsistenCloudBackupDelegate.kt`**

- Add `costumeStore` field to `EcosystemBackupRepository` (lazily built using `File(appContext.filesDir, "costumes")` and `AndroidCostumeBaseAssetsProvider(appContext)`).
- Keep `buildEcosystemZipBytes` backward-compatible with default `includeCostumes: Boolean = false`.
- Add `extractStagedCostumeEntry` inside `CostumeBackupCodec` (so both `EcosystemBackupRepository` and `EcosystemCostumeBackupTest` share one tested path!).
- Ensure `AsistenCloudBackupDelegate.importEcosystemZipBytes` invokes `onSyncCostumesAfterImport()` on `EcosystemZipImportResult.Success`.

- [ ] **Step 4: Run tests to verify pass**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.backup.*"`
Expected: PASS (existing `EcosystemSkillBackupTest` & `KontenKuBackupCodecTest` + new `CostumeBackupCodecTest` & `EcosystemCostumeBackupTest`).

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/backup/CostumeBackupCodec.kt \
        android/app/src/main/java/com/ecosystemku/assistant/data/backup/EcosystemBackupRepository.kt \
        android/app/src/main/java/com/ecosystemku/assistant/data/cloud/CloudBackupWorker.kt \
        android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenCloudBackupDelegate.kt \
        android/app/src/test/java/com/ecosystemku/assistant/data/backup/EcosystemCostumeBackupTest.kt
git commit -m "feat(backup): integrate custom costumes into Ecosystem ZIP v3 and Cloud Backup"
```

---

### Task 4: Dynamic Costume Loading in `Live2DStageController` & `stage.js`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/live2d/Live2DStageController.kt`
- Modify: `android/app/src/main/assets/live2d/stage.js`

**Interfaces:**
- Consumes: `CostumeOption.modelUrl` (`./characters/rem/Character.model3.json`, `./characters/rem_swimsuit/Character.model3.json`, or `/costumes/<id>/Character.model3.json` / `https://appassets.androidplatform.net/costumes/<id>/Character.model3.json`).
- Produces:
  - `Live2DStageController.setCostume(costume: String, modelUrl: String? = null)` (default param keeps existing callers compiling)
  - `WebViewAssetLoader` path handler `/costumes/` mapped to `File(context.filesDir, "costumes")`
  - `window.StageAPI.setCostume(name, modelUrl)` in `stage.js`
  - Error message format on permanent custom costume failure: `costume_load_failed:<id>:<reason>` (for `texture_invalid_after_load`, `internal_model_invalid`, HTTP/fetch error, missing `.moc3`); transient errors (`webgl_context_lost_on_init`, `renderer_gone`) keep their existing plain messages without the prefix.

- [ ] **Step 1: Update `Live2DStageController.kt`**

- Create `val costumesDir = File(context.filesDir, "costumes").apply { mkdirs() }` and add `.addPathHandler("/costumes/", WebViewAssetLoader.InternalStoragePathHandler(context, costumesDir))` to `WebViewAssetLoader.Builder()`.
- Track `private var pendingCostumeId: String = "maid"` and `private var pendingModelUrl: String? = null`.
- In `setCostume(costume: String, modelUrl: String? = null)`: normalize blank `costume` to `"maid"`, store both fields, and call `evalJs("window.StageAPI?.setCostume?.(${JSONObject.quote(pendingCostumeId)}, ${urlArg});")`.
- On initial `loadUrl`: include `?costume=${Uri.encode(pendingCostumeId)}` and `&modelUrl=${Uri.encode(it)}` when `pendingModelUrl != null`.
- In `onPageFinished`: pass both `pendingCostumeId` and `pendingModelUrl` to `window.StageAPI?.setCostume?.(...)`.

- [ ] **Step 2: Update `stage.js`**

- Replace `normalizeCostume` with `resolveCostumeEntry(name, modelUrl)`:
  - If `name` is in `COSTUME_MODELS` (`maid`/`swimsuit`), return `{ id: name, url: COSTUME_MODELS[name], isCustom: false }`.
  - Else if `modelUrl` starts with `https://appassets.androidplatform.net/costumes/` or `/costumes/` (and contains no `..`), normalize leading `/costumes/...` to `https://appassets.androidplatform.net/costumes/...` and return `{ id: name, url: normalizedUrl, isCustom: true }`.
  - Else return `maid` (`COSTUME_MODELS.maid`, `isCustom: false`).
- Update `loadCostumeModel(id, modelUrl)`:
  - Track `currentModelUrl` and `targetModelUrl`.
  - On permanent failure (`texture_invalid_after_load`, `internal_model_invalid`, or `catch (err)`) when `entry.isCustom` is `true`, call `reportError('costume_load_failed:' + entry.id + ':' + reason)`.
  - On `webgl_context_lost_on_init`, keep reporting `'webgl_context_lost_on_init'` (transient — no prefix).
- Update `window.StageAPI.setCostume = function (name, modelUrl)` to accept the optional second argument.

- [ ] **Step 3: Check JS syntax**

Run: `node --check android/app/src/main/assets/live2d/stage.js` (if `node` is installed) and `gradle :app:compileDebugKotlin` (from `android/`).
Expected: no syntax or compile errors.

- [ ] **Step 4: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/live2d/Live2DStageController.kt \
        android/app/src/main/assets/live2d/stage.js
git commit -m "feat(live2d): serve and load dynamic custom costumes via /costumes/ asset path"
```

---

### Task 5: `AsistenViewModel` State, Actions, Reset Preservation & Error Fallback

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`

**Interfaces:**
- Consumes: `CostumeStore`, `AndroidCostumeBaseAssetsProvider`, `CostumeOption`, `CostumePrefsKeys`, `Live2DStageController.setCostume(id, modelUrl)`, `AsistenCloudBackupDelegate` (`onSyncCostumesAfterImport`).
- Produces:
  - Fields on `AsistenUiState`:
    - `val availableCostumes: List<CostumeOption> = CostumeStore.builtInOptions()`
    - `val isImportingCostume: Boolean = false`
    - `val includeCostumesInManualBackup: Boolean = true`
    - `val includeCostumesInCloudBackup: Boolean = false`
  - Public methods on `AsistenViewModel`:
    - `fun refreshCostumes(reloadStageIfChanged: Boolean = false)`
    - `fun importCostumeZip(uri: Uri)`
    - `fun renameCostume(id: String, newName: String)`
    - `fun deleteCostume(id: String)`
    - `fun setRemCostume(costumeId: String)`
    - `fun setIncludeCostumesInManualBackup(enabled: Boolean)`
    - `fun setIncludeCostumesInCloudBackup(enabled: Boolean)`

- [ ] **Step 1: Add `CostumeStore` initialization & `AsistenUiState` fields**

- Instantiate `costumeStore = CostumeStore(File(app.filesDir, "costumes"), AndroidCostumeBaseAssetsProvider(app))`.
- On init (`Dispatchers.IO`), call `costumeStore.cleanupOrphanTempDirs()`.
- Load `availableCostumes = costumeStore.listCostumeOptions()`, `includeCostumesInManualBackup` (default `true`), `includeCostumesInCloudBackup` (default `false`).
- Validate `rawCostume = asistenPrefs.getString("asisten_rem_costume", "maid")` against `availableCostumes`; if missing, fall back to `"maid"` and persist `"maid"`.
- Pass `modelUrlWithVersion` (append `?v=${option.importedAtMs}` for custom costumes when `importedAtMs > 0L`) to `stageController.setCostume(option.id, modelUrl)`.
- Wire `onSyncCostumesAfterImport = { refreshCostumes(reloadStageIfChanged = true) }` into `AsistenCloudBackupDelegate`.

- [ ] **Step 2: Implement costume actions & permanent vs transient `onModelError` handling**

- `importCostumeZip(uri)`: set `isImportingCostume = true`, resolve display name from `OpenableColumns.DISPLAY_NAME` (or `uri.lastPathSegment`), open stream via `contentResolver.openInputStream(uri)` on `Dispatchers.IO`, call `costumeStore.importCostumeZip(...)`. On success, refresh list, activate the newly imported costume, and show banner `"Kostum \"${record.displayName}\" berhasil diimpor"`. On failure, show banner with the clear error message. Always clear `isImportingCostume = false`.
- `renameCostume(id, newName)` / `deleteCostume(id)`: run on `Dispatchers.IO`, refresh `availableCostumes`, and if the deleted costume was active, switch to `"maid"` and persist `"maid"`.
- `onModelError(message)`:
  - If `message.startsWith("costume_load_failed:")`: parse `failedId`, persist `"maid"` in `asisten_rem_costume`, update `_uiState` to `remCostume = "maid"`, trigger `stageController.setCostume("maid", null)`, and show banner `"Kostum gagal dimuat, kembali ke Maid"`.
  - Otherwise (including `webgl_context_lost_on_init` and `renderer_gone`): keep existing behavior (do NOT overwrite `asisten_rem_costume`).
- Verify `resetAssistantData()` and `resetAllEcosystemData()` do **not** call `costumeStore.deleteAllCustom()` or touch `asisten_rem_costume`.

- [ ] **Step 3: Compile & run unit tests**

Run: `gradle :app:testDebugUnitTest :app:compileDebugKotlin` (from `android/`)
Expected: PASS.

- [ ] **Step 4: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt
git commit -m "feat(asisten): wire dynamic costumes, import/manage actions, and safe WebGL fallback"
```

---

### Task 6: Setelan UI (Costume Picker, Manager Dialog & Backup Switches) + `MainActivity` Wiring

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanCostumeSection.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanBackupDataPage.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanCloudBackupDialog.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`

**Interfaces:**
- Consumes: `CostumeOption`, `AsistenViewModel` methods from Task 5.
- Produces:
  - `CostumeSelectorSection(...)` composable in `SetelanCostumeSection.kt`
  - `ManageCostumesDialog(...)` composable in `SetelanCostumeSection.kt` (rename dialog via `RemInputDialog` & delete confirmation via `RemAlertDialog`)
  - Updated `SetelanScreen`, `setelanBackupDataItems`, `CloudBackupDialog`, and `MainActivity` bindings.

- [ ] **Step 1: Create `SetelanCostumeSection.kt`**

- Header row: `"Kostum Rem"` + `"+ Impor ZIP"` pill button (shows compact progress indicator while `isImportingCostume == true`).
- `LazyRow` of selectable costume chips (`maid`, `swimsuit`, plus every imported costume; active chip uses `AccentBlue`/`ElevatedSurface` matching existing Setelan styling).
- Footer row (shown when custom costumes exist): `"<N> kostum impor • <X.X> MB"` + `"Kelola"` link opening `ManageCostumesDialog`.
- `ManageCostumesDialog`: lists custom costumes with `displayName`, formatted size MB, import date, rename icon button (`RemInputDialog`, max 40 chars), and delete icon button (`RemAlertDialog` confirmation). Built-in costumes are not listed as deletable.

- [ ] **Step 2: Integrate into `SetelanScreen.kt` and `MainActivity.kt`**

- Add `ActivityResultContracts.OpenDocument()` launcher in `SetelanScreen.kt` launched with `arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")`.
- Replace the 2-button `SegmentedPillButton` block in `SetelanScreen.kt` (~lines 1140–1170) with `CostumeSelectorSection(...)`.
- Add new parameters with defaults (`availableCostumes`, `isImportingCostume`, `includeCostumesInManualBackup`, `includeCostumesInCloudBackup`, `onImportCostumeZip`, `onRenameCostume`, `onDeleteCostume`, `onSetIncludeCostumesInManualBackup`, `onSetIncludeCostumesInCloudBackup`).
- Wire all state fields and callbacks in `MainActivity.kt`.

- [ ] **Step 3: Add backup switches to `SetelanBackupDataPage.kt` and `SetelanCloudBackupDialog.kt`**

- In `SetelanBackupDataPage.kt`: add a switch row `"Sertakan Kostum di Backup ZIP"` with subtitle showing `"<N> kostum • <X.X> MB"` (or `"Belum ada kostum impor"`).
- In `SetelanCloudBackupDialog.kt`: add a switch row `"Sertakan Kostum di Cloud Backup"` (default off) with helper text `"Berlaku untuk backup Drive manual maupun terjadwal karena menimpa 1 file yang sama."` and an amber warning line when `totalCustomBytes > 25L * 1024 * 1024`.

- [ ] **Step 4: Run full unit test suite & assemble debug APK**

Run: `gradle :app:testDebugUnitTest :app:assembleDebug` (from `android/`)
Expected: PASS and debug APK builds cleanly.

- [ ] **Step 5: Manual device verification checklist**

Test on device with the 2 real ZIPs from Rem Costume Studio:
1. Import `/storage/emulated/0/Download/Traningke3/New/rem_baju_tidur_costume.zip` and `rem_wedding_dress_costume.zip`.
2. Verify deduplication (`texture_00.png` and `Character.physics3.json` omitted from `<id>/`, total ~2.2 MB and ~3.4 MB).
3. Verify switching between `Maid`, `Swimsuit`, `Baju Tidur`, and `Wedding Dress` keeps expressions, blinking, lipsync, `wave`, and `explain` motions working.
4. Rename and delete a custom costume, confirming active costume falls back to `Maid` when deleted.
5. Run `Reset Asisten` and verify imported costumes remain intact.
6. Export ZIP v3 with switch ON and OFF; delete a costume and restore the ON backup (`Replace` and `Merge`); verify costumes and `activeCostumeId` behave per spec §5.5; verify restoring the OFF backup does NOT wipe existing costumes.

- [ ] **Step 6: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanCostumeSection.kt \
        android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt \
        android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanBackupDataPage.kt \
        android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanCloudBackupDialog.kt \
        android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt
git commit -m "feat(ui): add dynamic costume picker, manager dialog, and backup switches"
```

---

## Self-Review Check
- **Spec coverage:** §5.1–§5.2 (`CostumeStore`, SHA-256 dedup, `model3.json` rewriting, reset preservation) → Task 1 & 5; §5.3 (`WebViewAssetLoader`, `stage.js`, permanent vs transient fallback) → Task 4 & 5; §5.4 (`AsistenViewModel`, `SetelanScreen` picker/manager) → Task 5 & 6; §5.5 (`CostumeBackupCodec`, `EcosystemBackupRepository`, `CloudBackupWorker`, backup toggles) → Task 2, 3, & 6; §6 tests → Task 1, 2, 3, & 6.
- **Type consistency:** `CustomCostumeRecord`, `CostumeIndexDto`, `CostumeOption`, `CostumeBaseAssetsProvider`, `CostumesBackupMetaDto`, `CostumeUnpackResult`, `CostumeBackupCodec`, `CostumePrefsKeys` match across all tasks.
- **Scope note:** No task depends on changes outside the repository; `rem/` and `rem_swimsuit/` assets remain untouched.
