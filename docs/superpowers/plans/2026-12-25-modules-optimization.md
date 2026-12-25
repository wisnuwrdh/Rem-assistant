# EcosystemKu 7 Sub-App Modules Optimization Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Optimize all 7 EcosystemKu sub-app modules (`Daily OS`, `CuciMoney+`, `IdeKu`, `Kronik`, `LinkKu`, `KontenKu`, `Hesych`) across DB, security/memory, threading, CPU, LLM parsing, state management, Compose draw phase, UI modularity, and history query scalability in 3 sequential phases without functional or visual regressions.

**Architecture:** Approach A (Layered 3-Phase Rollout): Phase 1 lands Room `v22 -> v23` secondary B-tree indexes upfront (including Opsi 1A/2A composite indexes), `LinkkuMetaClient` SSRF/OOM hardening, SAF `Dispatchers.IO` offloading, `DailyOsModels` loop/allocation fixes, and uniform LLM parsing. Phase 2 decouples the 6 non-Hesych module states from monolithic `AsistenUiState` into `SharingStarted.WhileSubscribed(5_000)` `StateFlow` slices paired with an on-demand `SubAppSnapshotLoader` for `RemChatOrchestrator`/`AssistOverlayViewModel`, migrates `Canvas` blocks to `Modifier.drawWithCache`, shares a singleton `OkHttpClient`, and adds an incremental decryption cache to `HesychViewModel`. Phase 3 decomposes >500 LOC `@Composable` files and implements indexed full-history DAO queries for `CuciMoney+` (Opsi 1A) plus quarter-boundary chronological pagination with true global `Bab`/`Hal.` numbering for `Kronik` (Opsi 2A).

**Tech Stack:** Android Native (`compileSdk = 35`, `minSdk = 26`), Kotlin `2.0.21` (`kotlin-compose`, Strong Skipping Mode enabled by default), Jetpack Compose BOM `2024.10.01`, Room `2.6.1` (`exportSchema = true`, KSP), OkHttp `4.12.0`, `kotlinx.serialization` `1.7.3`, JUnit 4 (JVM unit tests) + AndroidX Room `MigrationTestHelper`.

**Spec:** [docs/superpowers/specs/2026-12-25-modules-optimization-design.md](../../specs/2026-12-25-modules-optimization-design.md)

## Global Constraints

- Zero new Gradle dependencies in `android/gradle/libs.versions.toml` or `android/app/build.gradle.kts` (no Coil, Paging 3, Hilt, etc.).
- Single Room schema bump `version = 22 -> 23` via `MIGRATION_22_23` (`CREATE INDEX IF NOT EXISTS ...` matching Room default index names 1:1); preserve all 7 FTS4 virtual tables & triggers.
- Zero visual/UX redesign and zero breaking changes to Ecosystem ZIP v3, Cloud Backup, or Rem chat tool/tag protocols.
- Preserve all cross-module sync flows: `IdeKu <-> CuciMoney+`, `LinkKu -> KontenKu`, `IdeKu -> KontenKu`, and `KontenKu -> Daily OS`.
- Every task ends with passing JVM unit tests (`gradle :app:testDebugUnitTest --no-daemon` inside `android/`, or CI verification if local JDK/Gradle is unavailable on-device) and a clean git commit.
- Update `README.md` at the end of Phase 3 to reflect Room `v23`, new modular files, and module optimizations.

## Review Focus

1. **Redirect SSRF via private-IP `Location` header in `LinkkuMetaClient.loadBitmap`:** A public `og:image` URL returning HTTP 302 to `http://127.0.0.1/secret.png` or `http://169.254.169.254/...` must be rejected and return `null` (pinned in Task 2).
2. **Mid-turn cache invalidation in `SubAppSnapshotLoader` / `PromptTurnCache`:** When step 0 of a Rem turn executes a write tool/tag (e.g., logging a `CuciMoney+` expense), step 1 must invalidate `turnCache.subAppContext` and see the freshly persisted row rather than stale pre-write state (pinned in Task 6).
3. **Plaintext clearing & metadata diffing in `HesychDecryptCache`:** Calling `lock()` / `onCleared()` must empty the cache completely; updating a non-secret metadata field (e.g., `favorite = true` or `category`) on an item whose ciphertext didn't change must still invalidate that row's cached `HesychVaultItem` while leaving sibling items untouched (pinned in Task 9).
4. **Old `pinned = true` entry in `Kronik` during quarter-boundary pagination (Opsi 2A):** An entry pinned in `2024-Q1` must stay in `2024-Q1` (never pulled alone into a `2026-Q3..Q4` window), and global `Bab` Roman numerals and `Hal.` page offsets for `2026-Q3..Q4` must already reflect `2024-Q1` before tapping *"Muat bab lebih lama"* (pinned in Task 12).
5. **Backward 6-month running-balance curve in `CuciMoney+` `AccountDetailModal` (Opsi 1A):** Reconstructing a 6-month balance curve from current `account.balance` requires fetching all account transactions from the 6-month window start through *today* (even when stepping to a past month or when the book has >300 transactions) so balances never drift (pinned in Task 11).

---

## File Structure Overview

### Phase 1 — DB, Security, Threading, CPU, & LLM Clients
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/{CuciMoneyEntities,DailyOsEntities,KronikEntryEntity,LinkkuEntities,IdekuEntities,KontenKuEntities,DailyOsDao,AssistantDatabase}.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt` (line 3705 -> `getMaxTodoSortOrder()`)
- Modify: `android/app/src/androidTest/java/com/ecosystemku/assistant/data/local/AssistantDatabaseMigrationTest.kt`
- Create: `android/app/src/test/java/com/ecosystemku/assistant/data/local/AssistantDatabaseMigrationSqlTest.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/LinkkuMetaClient.kt`
- Create: `android/app/src/test/java/com/ecosystemku/assistant/data/network/LinkkuMetaClientHelpersTest.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/SafFileIo.kt`
- Create: `android/app/src/test/java/com/ecosystemku/assistant/ui/apps/SafFileIoTest.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/{cucimoney/CuciMoneyScreen,dailyos/DailyOsScreen,ideku/IdekuScreen,kronik/KronikScreen,linkku/LinkkuScreen}.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsModels.kt`, `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/AppsHubScreen.kt`
- Create: `android/app/src/test/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsStatsOptimizationTest.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/{DailyOsAiClient,IdekuAiClient,KronikMoodClient}.kt`
- Create: `android/app/src/test/java/com/ecosystemku/assistant/data/network/ModuleAiClientsParsingTest.kt`

### Phase 2 — State Isolation, Render Pipeline, & Hesych
- Create: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/SubAppSnapshotLoader.kt`
- Create: `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/SubAppSnapshotLoaderTest.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/{RemPromptBuilder,RemChatOrchestrator,AsistenPipelineFactory}.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/assist/AssistOverlayViewModel.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/{AsistenViewModel,AsistenSubAppActions,AsistenCuciMoneyActions,AsistenProductivityActions,AsistenLifeContentActions}.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`, `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/AppsHubScreen.kt`
- Create: `android/app/src/test/java/com/ecosystemku/assistant/ui/asisten/SubAppSliceHelpersTest.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/{cucimoney/CuciMoneyWalletCards,cucimoney/CuciMoneyTabsSecondary,kronik/KronikThemes,dailyos/DailyOsScreen}.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/network/AppHttpClient.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/hesych/HesychDecryptCache.kt`
- Create: `android/app/src/test/java/com/ecosystemku/assistant/data/hesych/HesychDecryptCacheTest.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ChatSseClient.kt`, `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/hesych/HesychViewModel.kt`

### Phase 3 — UI Modularization, History Query Scalability, & Docs Sync
- Split: `LinkkuScreen.kt` (+ `LinkkuComponents.kt`, `LinkkuDialogs.kt`), `DailyOsScreen.kt` (+ `DailyOsHabitTab.kt`, `DailyOsTodoTab.kt`, `DailyOsStatsTab.kt`, `DailyOsAiTab.kt`), `CuciMoneyTabsPrimary`/`Secondary`/`TransactionModal` (+ `CuciMoneyAccountModals.kt`, `CuciMoneyCharts.kt`), `KronikScreen.kt` (+ `KronikSpreadView.kt`, `KronikEditorView.kt`), `KontenKuScreen`/`Modals` (+ `KontenKuDapurTab.kt`, `KontenKuJadwalTab.kt`, `KontenKuProfilTab.kt`, `KontenKuEditorModals.kt`, `KontenKuAiModals.kt`).
- Modify: `CuciMoneyDao.kt`, `CuciMoneyModels.kt`, `AsistenCuciMoneyActions.kt`, `AsistenViewModel.kt`, `CuciMoneyScreen.kt`, `CuciMoneyTabsPrimary.kt`, `CuciMoneyTabsSecondary.kt`
- Create: `android/app/src/test/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyHistoryAggregationTest.kt`
- Modify: `KronikDao.kt`, `KronikModels.kt`, `AsistenViewModel.kt`, `KronikScreen.kt`, `KronikSpreadView.kt`, `MainActivity.kt`
- Modify: `android/app/src/test/java/com/ecosystemku/assistant/ui/apps/kronik/KronikChaptersTest.kt`
- Modify: `README.md`

---

## Phase 1 — Fondasi DB, Keamanan, Threading, CPU, & AI Client

### Task 1: Room `v22 -> v23` Secondary Indexes, `MIGRATION_22_23`, & `DailyOsDao.getMaxTodoSortOrder()`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/CuciMoneyEntities.kt:45-71`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/DailyOsEntities.kt:23-34`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/KronikEntryEntity.kt:7-25`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/LinkkuEntities.kt:7-19`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/IdekuEntities.kt:7-21`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/KontenKuEntities.kt:19-40`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/DailyOsDao.kt:18-28`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/AssistantDatabase.kt:48,736-766`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt:3700-3712`
- Modify: `android/app/src/androidTest/java/com/ecosystemku/assistant/data/local/AssistantDatabaseMigrationTest.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/local/AssistantDatabaseMigrationSqlTest.kt`

**Interfaces:**
- Consumes: Existing Room v22 schema & `AssistantDatabase.ALL_MIGRATIONS`.
- Produces:
  - `AssistantDatabase` at `version = 23` with `internal val MIGRATION_22_23_INDEX_SQL: List<String>` and `MIGRATION_22_23` registered in `ALL_MIGRATIONS`.
  - Exact Room default index names (13 indexes total across 7 tables):
    - `cuci_transactions`: `index_cuci_transactions_bookId_date_createdAt`, `index_cuci_transactions_bookId_accountId_date`, `index_cuci_transactions_bookId_categoryId`, `index_cuci_transactions_transferPair`, `index_cuci_transactions_accountId`
    - `cuci_master_budgets`: `index_cuci_master_budgets_bookId_year_month`
    - `dailyos_todos`: `index_dailyos_todos_done_deadline_sortOrder`
    - `kronik_entries`: `index_kronik_entries_isArchived_date`, `index_kronik_entries_isArchived_pinned_date`
    - `linkku_links`: `index_linkku_links_isPrivate_ts`
    - `ideku_ideas`: `index_ideku_ideas_type_status`
    - `content_items`: `index_content_items_scheduledDate_status`, `index_content_items_updatedAt`
  - `DailyOsDao.getMaxTodoSortOrder(): Int` (`COALESCE(MAX(sortOrder), -1)`).

- [ ] **Step 1: Write the failing JVM unit test for `MIGRATION_22_23` SQL & entity index parity**

Create `AssistantDatabaseMigrationSqlTest.kt` with assertions:
```kotlin
@Test
fun migration22To23StatementsMatchEntityIndexAnnotations() {
    val sqls = AssistantDatabase.MIGRATION_22_23_INDEX_SQL
    assertEquals(13, sqls.size)
    assertTrue(sqls.all { it.startsWith("CREATE INDEX IF NOT EXISTS ") })
    assertTrue(sqls.any { it.contains("`index_cuci_transactions_bookId_date_createdAt`") })
    assertTrue(sqls.any { it.contains("`index_cuci_transactions_bookId_accountId_date`") })
    assertTrue(sqls.any { it.contains("`index_cuci_transactions_bookId_categoryId`") })
    assertTrue(sqls.any { it.contains("`index_cuci_transactions_transferPair`") })
    assertTrue(sqls.any { it.contains("`index_cuci_transactions_accountId`") })
    assertTrue(sqls.any { it.contains("`index_cuci_master_budgets_bookId_year_month`") })
    assertTrue(sqls.any { it.contains("`index_dailyos_todos_done_deadline_sortOrder`") })
    assertTrue(sqls.any { it.contains("`index_kronik_entries_isArchived_date`") })
    assertTrue(sqls.any { it.contains("`index_kronik_entries_isArchived_pinned_date`") })
    assertTrue(sqls.any { it.contains("`index_linkku_links_isPrivate_ts`") })
    assertTrue(sqls.any { it.contains("`index_ideku_ideas_type_status`") })
    assertTrue(sqls.any { it.contains("`index_content_items_scheduledDate_status`") })
    assertTrue(sqls.any { it.contains("`index_content_items_updatedAt`") })
    assertEquals(22, AssistantDatabase.ALL_MIGRATIONS.size)
    assertEquals(22, AssistantDatabase.ALL_MIGRATIONS.last().startVersion)
    assertEquals(23, AssistantDatabase.ALL_MIGRATIONS.last().endVersion)
}
```
Also verify via reflection on `@Entity` annotations (or explicit index-name parity helper) that each of the 7 entity classes declares the exact matching `Index(value = [...])` entries.

- [ ] **Step 2: Run unit test to verify it fails**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.local.AssistantDatabaseMigrationSqlTest" --no-daemon`
Expected: FAIL (`MIGRATION_22_23_INDEX_SQL` unresolved).

- [ ] **Step 3: Add `@Index` annotations to the 7 entities, bump `AssistantDatabase` to `version = 23`, add `MIGRATION_22_23`, and add `DailyOsDao.getMaxTodoSortOrder()`**

1. Add `indices = [...]` on `CuciTransactionEntity`, `CuciMasterBudgetEntity`, `DailyOsTodoEntity`, `KronikEntryEntity`, `LinkkuLinkEntity`, `IdekuIdeaEntity`, `ContentItemEntity` with the exact columns in **Interfaces**.
2. In `AssistantDatabase.kt`, bump `version = 23`, define `internal val MIGRATION_22_23_INDEX_SQL: List<String>` with backtick-quoted table/index/column names matching Room's exact naming, define `MIGRATION_22_23` iterating `MIGRATION_22_23_INDEX_SQL.forEach(db::execSQL)`, and append `MIGRATION_22_23` to `ALL_MIGRATIONS`.
3. Add `@Query("SELECT COALESCE(MAX(sortOrder), -1) FROM dailyos_todos") suspend fun getMaxTodoSortOrder(): Int` to `DailyOsDao.kt`, and replace `(dailyOsDao.getAllTodos().maxOfOrNull { it.sortOrder } ?: -1) + 1` in `AsistenViewModel.kt:3705` with `dailyOsDao.getMaxTodoSortOrder() + 1`.
4. Update `AssistantDatabaseMigrationTest.kt` to test `v22 -> v23` (verifying all 13 index names in `sqlite_master`) and `v1 -> v23` preserving legacy data & FTS4 triggers.

- [ ] **Step 4: Run tests and verify KSP schema `23.json` index parity**

Run (in `android/`): `gradle :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin --no-daemon`
Verify: All tests PASS and inspect generated `android/app/schemas/.../23.json` to confirm every `createSql` index matches `MIGRATION_22_23_INDEX_SQL` 1:1.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/local/ android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt android/app/src/androidTest/java/com/ecosystemku/assistant/data/local/AssistantDatabaseMigrationTest.kt android/app/src/test/java/com/ecosystemku/assistant/data/local/AssistantDatabaseMigrationSqlTest.kt
git commit -m "perf(db): bump Room to v23 with 13 module indexes and maxTodoSortOrder aggregate"
```

---

### Task 2: Hardening & Byte-Bounded Bitmap Decoding in `LinkkuMetaClient`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/LinkkuMetaClient.kt:31,192-238`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/network/LinkkuMetaClientHelpersTest.kt`

**Interfaces:**
- Consumes: `UrlSafetyFilter.validatePublicHttpUrl`, `UrlSafetyFilter.isSafePublicAddress`, existing `safeUrlClient` (`followRedirects(false)` + public DNS guard).
- Produces:
  - Internal pure helpers on `LinkkuMetaClient.Companion`:
    - `const val MAX_IMAGE_BYTES = 4 * 1024 * 1024`
    - `const val TARGET_THUMB_MAX_PX = 512`
    - `const val BITMAP_CACHE_MAX_KB = 8 * 1024`
    - `internal fun isAllowedImageContentType(contentType: String?): Boolean`
    - `internal fun computeInSampleSize(srcWidth: Int, srcHeight: Int, maxDimPx: Int = TARGET_THUMB_MAX_PX): Int`
    - `internal fun readBoundedBytesOrNull(source: BufferedSource?, maxBytes: Int = MAX_IMAGE_BYTES): ByteArray?`
    - `internal fun resolveSafeRedirectUrl(currentUrl: String, locationHeader: String?): String?` (returns normalized URL only if `UrlSafetyFilter.validatePublicHttpUrl` returns `UrlValidationResult.Safe`)
    - `internal fun extractYoutubeId(url: String): String?` (backed by hoisted `private val YOUTUBE_ID_REGEX`)

- [ ] **Step 1: Write the failing unit tests (including Review Focus #1: private-IP redirect SSRF)**

Create `LinkkuMetaClientHelpersTest.kt` asserting:
```kotlin
@Test fun computeInSampleSize_returnsSmallestPowerOfTwoFittingTargetMaxDim() {
    assertEquals(1, LinkkuMetaClient.computeInSampleSize(400, 300, 512))
    assertEquals(2, LinkkuMetaClient.computeInSampleSize(1000, 800, 512))
    assertEquals(4, LinkkuMetaClient.computeInSampleSize(1200, 800, 512))
    assertEquals(8, LinkkuMetaClient.computeInSampleSize(4000, 3000, 512))
    assertEquals(1, LinkkuMetaClient.computeInSampleSize(0, 0, 512))
}
@Test fun readBoundedBytesOrNull_rejectsPayloadExceedingCap() {
    val ok = Buffer().write(ByteArray(1024))
    assertEquals(1024, LinkkuMetaClient.readBoundedBytesOrNull(ok, 1024)?.size)
    val tooLarge = Buffer().write(ByteArray(1025))
    assertNull(LinkkuMetaClient.readBoundedBytesOrNull(tooLarge, 1024))
}
@Test fun isAllowedImageContentType_acceptsImageAndBlankRejectsHtml() {
    assertTrue(LinkkuMetaClient.isAllowedImageContentType("image/jpeg; charset=utf-8"))
    assertTrue(LinkkuMetaClient.isAllowedImageContentType(""))
    assertFalse(LinkkuMetaClient.isAllowedImageContentType("text/html"))
    assertFalse(LinkkuMetaClient.isAllowedImageContentType("application/octet-stream"))
}
@Test fun resolveSafeRedirectUrl_blocksPrivateIpAndLocalhostTargets() {
    // Review Focus #1: SSRF redirect bypass
    assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "http://127.0.0.1/secret.png"))
    assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "http://169.254.169.254/latest/meta-data"))
    assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "file:///etc/passwd"))
    assertEquals(
        "https://example.com/cdn/thumb.webp",
        LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "/cdn/thumb.webp")
    )
}
@Test fun extractYoutubeId_parsesWatchShortAndYoutuBe() {
    assertEquals("dQw4w9WgXcQ", LinkkuMetaClient.extractYoutubeId("https://youtu.be/dQw4w9WgXcQ"))
    assertEquals("dQw4w9WgXcQ", LinkkuMetaClient.extractYoutubeId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
    assertNull(LinkkuMetaClient.extractYoutubeId("https://example.com/video"))
}
```

- [ ] **Step 2: Run test to verify it fails**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.LinkkuMetaClientHelpersTest" --no-daemon`
Expected: FAIL (helpers missing).

- [ ] **Step 3: Harden `LinkkuMetaClient.kt`**

1. Replace `bitmapCache` with `object : LruCache<String, Bitmap>(BITMAP_CACHE_MAX_KB) { override fun sizeOf(key: String, value: Bitmap): Int = (value.allocationByteCount / 1024).coerceAtLeast(1) }`.
2. Rewrite `loadBitmap(url: String)`: validate initial URL via `UrlSafetyFilter.validatePublicHttpUrl`, loop up to `MAX_REDIRECT_HOPS` using `safeUrlClient`, resolve redirects via `resolveSafeRedirectUrl`, enforce `isAllowedImageContentType(resp.header("Content-Type"))`, read at most `MAX_IMAGE_BYTES` via `readBoundedBytesOrNull(resp.body?.source(), MAX_IMAGE_BYTES)`, run two-pass `BitmapFactory.decodeByteArray` (`inJustDecodeBounds = true` -> `computeInSampleSize` -> decode), cache under original `url`.
3. Hoist `YOUTUBE_ID_REGEX` in `companion object` and delegate `extractYoutubeId`.

- [ ] **Step 4: Run tests to verify pass**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.LinkkuMetaClientHelpersTest" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/network/LinkkuMetaClient.kt android/app/src/test/java/com/ecosystemku/assistant/data/network/LinkkuMetaClientHelpersTest.kt
git commit -m "fix(linkku): harden loadBitmap against SSRF, cap bytes, downsample, and byte-bound LruCache"
```

---

### Task 3: Offload SAF Disk I/O to `Dispatchers.IO` Across 5 Modules

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/SafFileIo.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyScreen.kt:168-212`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsScreen.kt:175-210`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/ideku/IdekuScreen.kt:132-151,295-320`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kronik/KronikScreen.kt:197-232`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/linkku/LinkkuScreen.kt:209-250`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/ui/apps/SafFileIoTest.kt`

**Interfaces:**
- Produces `object SafFileIo` in `com.ecosystemku.assistant.ui.apps`:
  - `suspend fun writeUtf8(context: Context, uri: Uri, content: String, dispatcher: CoroutineDispatcher = Dispatchers.IO): Result<Unit>`
  - `suspend fun readUtf8(context: Context, uri: Uri, dispatcher: CoroutineDispatcher = Dispatchers.IO): Result<String>`
  - `internal suspend fun <T> runIo(dispatcher: CoroutineDispatcher = Dispatchers.IO, block: () -> T): Result<T>` (testable pure wrapper verifying non-caller dispatcher execution + exception capture).

- [ ] **Step 1: Write the failing unit test for `SafFileIo`**

Create `SafFileIoTest.kt`:
```kotlin
@Test fun runIo_executesOnProvidedDispatcherAndReturnsValue() = runBlocking {
    val callerThread = Thread.currentThread().name
    var workerThread = ""
    val res = SafFileIo.runIo(Dispatchers.IO) {
        workerThread = Thread.currentThread().name
        "ok"
    }
    assertTrue(res.isSuccess)
    assertEquals("ok", res.getOrNull())
    assertNotEquals(callerThread, workerThread)
}
@Test fun runIo_capturesExceptionAsFailure() = runBlocking {
    val res = SafFileIo.runIo(Dispatchers.IO) { throw IllegalStateException("disk full") }
    assertTrue(res.isFailure)
    assertEquals("disk full", res.exceptionOrNull()?.message)
}
```

- [ ] **Step 2: Run test to verify it fails**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.ui.apps.SafFileIoTest" --no-daemon`
Expected: FAIL (`SafFileIo` unresolved).

- [ ] **Step 3: Implement `SafFileIo.kt` and migrate all SAF launchers in the 5 screens**

1. Implement `SafFileIo` using `withContext(dispatcher) { runCatching { ... } }`, throwing `IllegalStateException("Tidak bisa membuka stream file")` if `openInputStream`/`openOutputStream` returns `null`.
2. Replace every direct `contentResolver.openInputStream`/`openOutputStream` call in `CuciMoneyScreen.kt`, `DailyOsScreen.kt`, `IdekuScreen.kt`, `KronikScreen.kt`, and `LinkkuScreen.kt` with `scope.launch { SafFileIo.writeUtf8(...) / readUtf8(...) }` so all file I/O runs off `Main` while UI state/toast updates remain on `Main`.
3. Grep `openInputStream\|openOutputStream` across `ui/apps/` to verify the ONLY remaining direct calls are inside `SafFileIo.kt` and `HesychExtraSheets.kt` (which already uses `withContext(Dispatchers.IO)`).

- [ ] **Step 4: Run tests and verify compilation**

Run (in `android/`): `gradle :app:testDebugUnitTest :app:compileDebugKotlin --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/apps/ android/app/src/test/java/com/ecosystemku/assistant/ui/apps/SafFileIoTest.kt
git commit -m "perf(io): offload SAF export/import streams to Dispatchers.IO across 5 modules"
```

---

### Task 4: Optimize `DailyOsModels` Loops & Hoist Formatters/Regexes

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsModels.kt:366-396,545-820`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsScreen.kt:1840-1850`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/AppsHubScreen.kt:83-116`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsStatsOptimizationTest.kt`

**Interfaces:**
- Produces on `DailyOsHelpers`:
  - `fun isHabitScheduled(activeDays: Set<Int>, dayOfWeek: Int): Boolean`
  - `fun isHabitScheduled(habit: DailyOsHabitEntity, date: LocalDate): Boolean`
  - `fun formatMonthYear(ym: YearMonth): String` (backed by hoisted `fmtMonthYear`)
  - Hoisted `private val fmtMonthYear`, `fmtTrendShort`, `fmtTrendLong`, `REGEX_NEWLINE_WS`, `REGEX_ISO_DATE_PREFIX`.
  - Exact behavioral parity for `calculateHabitStreak`, `calculateOverallStreak`, `calculate7DayAvgPct`, `calculateTrendPoints`, `getHabitStats30Days`, `buildSummaryMarkdown`.

- [ ] **Step 1: Write comprehensive parity & edge-case tests**

Create `DailyOsStatsOptimizationTest.kt` asserting:
```kotlin
@Test fun isHabitScheduled_setOverloadMatchesStringOverloadAcrossAllWeekdays() {
    val monWedFri = setOf(1, 3, 5)
    val habit = DailyOsHabitEntity(id = "h1", name = "Lari", activeDaysJson = "[1,3,5]")
    for (day in 0..6) {
        val date = LocalDate.of(2026, 12, 20).plusDays(day.toLong()) // 2026-12-20 is Sunday (0)
        assertEquals(
            DailyOsHelpers.isHabitScheduled(habit, date.toString()),
            DailyOsHelpers.isHabitScheduled(monWedFri, DailyOsHelpers.dayOfWeekNum(date))
        )
    }
    assertTrue(DailyOsHelpers.isHabitScheduled(emptySet(), 0))
}
@Test fun calculateOverallStreak_skipsUnscheduledDaysAndExitsEarlyWhenNoLogs() {
    val emptyHabit = DailyOsHabitEntity(id = "h0", name = "Kosong")
    assertEquals(0, DailyOsHelpers.calculateOverallStreak(listOf(emptyHabit), "2026-12-22"))
    val weekdayHabit = DailyOsHabitEntity(
        id = "h1", name = "Kerja", activeDaysJson = "[1,2,3,4,5]",
        historyJson = """{"2026-12-18":[{"id":"main"}],"2026-12-21":[{"id":"main"}]}"""
    )
    assertEquals(2, DailyOsHelpers.calculateOverallStreak(listOf(weekdayHabit), "2026-12-22"))
}
@Test fun calculateHabitStreak_and30DayStats_preserveRatesAndWeakDays() {
    val friSkipHabit = DailyOsHabitEntity(
        id = "h2", name = "Gym", activeDaysJson = "[1,3,5]",
        historyJson = """{"2026-12-21":[{"id":"main"}],"2026-12-16":[{"id":"main"}],"2026-12-14":[{"id":"main"}]}"""
    )
    val stats = DailyOsHelpers.getHabitStats30Days(listOf(friSkipHabit), "2026-12-22")
    assertEquals(1, stats.size)
    assertTrue("Jumat" in stats[0].weakDays)
    assertEquals(DailyOsHelpers.calculateHabitStreak(friSkipHabit, "2026-12-22"), stats[0].currentStreak)
}
@Test fun formatMonthYear_andTrendPoints_andSummaryMarkdown_produceExpectedFormattedOutput() {
    assertEquals("Desember 2026", DailyOsHelpers.formatMonthYear(YearMonth.of(2026, 12)))
    val h = DailyOsHabitEntity(id = "h3", name = "Baca | Buku\nPagi", historyJson = """{"2026-12-22":[{"id":"main"}]}""")
    assertEquals(14, DailyOsHelpers.calculateTrendPoints(listOf(h), 14, "2026-12-22").size)
    val (_, md) = DailyOsHelpers.buildSummaryMarkdown(listOf(h), emptyList(), "week", 0, "2026-12-22")
    assertTrue(md.contains("Baca \\| Buku Pagi"))
}
```

- [ ] **Step 2: Run test to verify new overload test fails before implementation**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.ui.apps.dailyos.DailyOsStatsOptimizationTest" --no-daemon`
Expected: FAIL (`isHabitScheduled(Set<Int>, Int)` / `formatMonthYear` unresolved).

- [ ] **Step 3: Optimize `DailyOsModels.kt`, `DailyOsScreen.kt:1844`, and `AppsHubScreen.kt:111`**

1. Hoist `fmtMonthYear`, `fmtTrendShort`, `fmtTrendLong`, `REGEX_NEWLINE_WS`, and `REGEX_ISO_DATE_PREFIX` in `DailyOsHelpers` (reuse existing `fmtFullDate` instead of duplicating `longFmt`).
2. Add `isHabitScheduled(activeDays: Set<Int>, dayOfWeek: Int)` and `isHabitScheduled(habit, date: LocalDate)`; delegate string overload to `LocalDate` overload.
3. Refactor `calculateHabitStreak` and `calculateOverallStreak` to pre-parse `activeDays: Set<Int>` and `history` once, compute `earliestLogDate` across non-empty log dates (return `0` immediately if none; exit loop when `cur.isBefore(earliestLogDate)`), and iterate directly without `activeHabits.filter` allocations or `LocalDate.parse` inside the loop.
4. Refactor `calculate7DayAvgPct`, `calculateTrendPoints`, `getHabitStats30Days` (compute streak & weekday histograms directly from pre-parsed `hist`/`activeDays` and `LocalDate` without re-parsing date strings), and `buildSummaryMarkdown`.
5. Replace inline `DateTimeFormatter.ofPattern("MMMM yyyy", idLocale)` at `DailyOsScreen.kt:1844` with `DailyOsHelpers.formatMonthYear(calMonth)`.
6. Replace `SimpleDateFormat` at `AppsHubScreen.kt:111` with a hoisted top-level `private val HUB_DATE_FMT = DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy", Locale("in", "ID"))` + `LocalDate.now()`.

- [ ] **Step 4: Run all DailyOs unit tests**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.ui.apps.dailyos.*" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/apps/dailyos/ android/app/src/main/java/com/ecosystemku/assistant/ui/apps/AppsHubScreen.kt android/app/src/test/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsStatsOptimizationTest.kt
git commit -m "perf(dailyos): eliminate per-day LocalDate parsing in streak loops and hoist formatters"
```

---

### Task 5: Unify Module LLM Client Parsing & Error Resilience

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/DailyOsAiClient.kt:177-280,368-405`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/IdekuAiClient.kt:89-99`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/KronikMoodClient.kt:31-50`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/network/ModuleAiClientsParsingTest.kt`

**Interfaces:**
- Consumes: `DirectLlmClient.extractFirstValidJsonElement(raw, parser)` and `DirectLlmClient.unwrapThinkAndCodeFence(raw)`.
- Produces internal testable pure parsers:
  - `DailyOsAiClient.Companion`:
    - `internal fun parseCoachMemoryResponse(raw: String): DailyOsAiResult<DailyOsCoachMemoryDto>`
    - `internal fun parseSmartTodoResponse(raw: String): DailyOsAiResult<List<DailyOsParsedTodoDto>>`
    - `internal fun parseRecommendationsResponse(raw: String): DailyOsAiResult<List<DailyOsRekomTodoDto>>`
  - `IdekuAiClient.Companion.cleanResponseText(raw: String): String`
  - `KronikMoodClient.Companion.parseMoodResponse(raw: String): KronikMoodDetectResult`

- [ ] **Step 1: Write the failing unit tests covering `<think>` blocks, prose wrappers, single-object fallback, and quota errors**

Create `ModuleAiClientsParsingTest.kt`:
```kotlin
@Test fun dailyOsParseCoachMemory_extractsJsonFromProseAndThinkBlock() {
    val raw = "<think>analyzing...</think>\nBerikut hasilnya:\n{\"patterns\":\"konsisten pagi\",\"weakSpots\":\"\",\"strengths\":\"streak\",\"coachInsight\":\"pertahankan\",\"confidence\":\"high\"}\nSemoga membantu!"
    val res = DailyOsAiClient.parseCoachMemoryResponse(raw) as DailyOsAiResult.Success
    assertEquals("konsisten pagi", res.data.patterns)
    assertEquals("-", res.data.weakSpots)
}
@Test fun dailyOsParseSmartTodo_extractsArrayAndSingleObjectFromWrappedResponse() {
    val raw = "Oke ini tugasnya:\n[{\"judul\":\"Baca 10 halaman\",\"deadline\":\"2026-12-26\",\"priority\":\"hari ini\",\"subtasks\":[\"Siapkan buku\"]}]\nDone."
    val res = DailyOsAiClient.parseSmartTodoResponse(raw) as DailyOsAiResult.Success
    assertEquals(1, res.data.size)
    assertEquals("urgent", res.data[0].priority)
}
@Test fun dailyOsParseRecommendations_handlesWrappedJsonAndCapsAt5() {
    val items = (1..6).joinToString(",") { "{\"judul\":\"Task $it\",\"deadline\":null,\"priority\":\"soon\",\"alasan\":\"relevan\"}" }
    val res = DailyOsAiClient.parseRecommendationsResponse("<think>plan</think>\nRekomendasi:\n[$items]\nSelesai") as DailyOsAiResult.Success
    assertEquals(5, res.data.size)
    assertEquals("Task 1", res.data.first().judul)
}
@Test fun idekuCleanResponseText_stripsThinkBlockAndCodeFence() {
    val raw = "<think>reasoning</think>\n```markdown\n- Langkah 1\n```"
    assertEquals("- Langkah 1", IdekuAiClient.cleanResponseText(raw))
}
@Test fun kronikParseMoodResponse_ignoresMoodWordInsideThinkBlock() {
    val raw = "<think>Bukan Lelah tapi lebih cocok Fokus</think>\nFokus."
    val res = KronikMoodClient.parseMoodResponse(raw) as KronikMoodDetectResult.Success
    assertEquals("Fokus", res.mood)
}
```

- [ ] **Step 2: Run test to verify it fails**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.ModuleAiClientsParsingTest" --no-daemon`
Expected: FAIL (companion parsers unresolved).

- [ ] **Step 3: Implement companion parsers and wire them into `DailyOsAiClient`, `IdekuAiClient`, and `KronikMoodClient`**

1. In `DailyOsAiClient.kt`: delegate response parsing in `analyzeCoachMemory`, `parseSmartTodo`, and `getRecommendations` to `parseCoachMemoryResponse`, `parseSmartTodoResponse`, and `parseRecommendationsResponse`, all powered by `DirectLlmClient.extractFirstValidJsonElement(raw, json)`.
2. In `IdekuAiClient.kt`: pass `text` through `cleanResponseText(text)` using `DirectLlmClient.unwrapThinkAndCodeFence(raw).trim()`, returning `Failure("Respons AI kosong.")` if blank.
3. In `KronikMoodClient.kt`: pass `raw` through `parseMoodResponse(raw)` which first calls `DirectLlmClient.unwrapThinkAndCodeFence(raw)` before matching `VALID_MOODS`.

- [ ] **Step 4: Run all network client tests**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.*" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/network/DailyOsAiClient.kt android/app/src/main/java/com/ecosystemku/assistant/data/network/IdekuAiClient.kt android/app/src/main/java/com/ecosystemku/assistant/data/network/KronikMoodClient.kt android/app/src/test/java/com/ecosystemku/assistant/data/network/ModuleAiClientsParsingTest.kt
git commit -m "fix(ai): harden DailyOs, IdeKu, and Kronik LLM clients with shared JSON/think extraction"
```

---

## Phase 2 — State Isolation, Render Pipeline, & `Hesych`

### Task 6: Introduce `SubAppSnapshotLoader` & Decouple `RemChatOrchestrator` + `AssistOverlayViewModel`

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/SubAppSnapshotLoader.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt:46-54`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt:48-115,365-395,705-735,820-850,955-980`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/AsistenPipelineFactory.kt:18-155`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/assist/AssistOverlayViewModel.kt:340-460`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/SubAppSnapshotLoaderTest.kt`

**Interfaces:**
- Produces:
  - `data class SubAppContextSnapshot(val totalKronikCount: Int, val cuciMoneyState: CuciMoneyUiState, val linkkuState: LinkkuUiState, val idekuState: IdekuUiState, val dailyOsState: DailyOsUiState, val kontenKuState: KontenKuUiState)`
  - `interface SubAppContextProvider { suspend fun loadContext(): SubAppContextSnapshot }`
  - `class SubAppSnapshotLoader(private val db: AssistantDatabase, private val cuciPrefs: SharedPreferences, private val dailyOsPrefs: SharedPreferences, private val idekuPrefs: SharedPreferences, private val linkkuPrefs: SharedPreferences) : SubAppContextProvider` with `suspend fun ensureDefaultSeeded()` (guarded by `Mutex` + `AtomicBoolean` for CuciMoney default book/accounts/categories & LinkKu default categories) and `override suspend fun loadContext(): SubAppContextSnapshot` (runs on `Dispatchers.IO`, uses `kronikDao.countVisible()` without loading journal bodies).
  - `PromptTurnCache.subAppContext: SubAppContextSnapshot?` + helper `internal suspend fun resolveTurnSubAppContext(turnCache: PromptTurnCache, provider: SubAppContextProvider): SubAppContextSnapshot` and `turnCache.invalidateSubAppContext()`.
  - Slim `OrchestratorSnapshot`: remove `totalKronikCount`, `cuciMoneyState`, `linkkuState`, `idekuState`, `dailyOsState`, `kontenKuState` (keep only lightweight assistant UI/config fields).

- [ ] **Step 1: Write the failing unit tests (including Review Focus #2: mid-turn write invalidation)**

Create `SubAppSnapshotLoaderTest.kt`:
```kotlin
@Test fun resolveTurnSubAppContext_cachesWithinTurnAndReloadsAfterInvalidation() = runBlocking {
    // Review Focus #2: step 0 loads context, write tool invalidates cache, step 1 sees updated tx count
    var calls = 0
    val provider = object : SubAppContextProvider {
        override suspend fun loadContext(): SubAppContextSnapshot {
            calls++
            return SubAppContextSnapshot(
                totalKronikCount = calls,
                cuciMoneyState = CuciMoneyUiState(currentBookId = calls.toLong()),
                linkkuState = LinkkuUiState(),
                idekuState = IdekuUiState(),
                dailyOsState = DailyOsUiState(),
                kontenKuState = KontenKuUiState()
            )
        }
    }
    val cache = PromptTurnCache()
    val first = resolveTurnSubAppContext(cache, provider)
    val second = resolveTurnSubAppContext(cache, provider)
    assertEquals(1, calls)
    assertEquals(first, second)

    cache.invalidateSubAppContext()
    val afterWrite = resolveTurnSubAppContext(cache, provider)
    assertEquals(2, calls)
    assertEquals(2, afterWrite.totalKronikCount)
    assertEquals(2L, afterWrite.cuciMoneyState.currentBookId)
}
@Test fun resolveActiveBookId_fallsBackToFirstBookWhenSavedMissing() {
    val books = listOf(CuciBookEntity(id = 7L, name = "Utama"), CuciBookEntity(id = 8L, name = "Tabungan"))
    assertEquals(8L, SubAppSnapshotLoader.resolveActiveBookId(books, savedBookId = 8L))
    assertEquals(7L, SubAppSnapshotLoader.resolveActiveBookId(books, savedBookId = 999L))
    assertEquals(1L, SubAppSnapshotLoader.resolveActiveBookId(emptyList(), savedBookId = 999L))
}
```

- [ ] **Step 2: Run test to verify it fails**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.domain.asisten.SubAppSnapshotLoaderTest" --no-daemon`
Expected: FAIL (`SubAppContextProvider` / `resolveTurnSubAppContext` unresolved).

- [ ] **Step 3: Implement `SubAppSnapshotLoader`, wire into `RemChatOrchestrator` & `AsistenPipelineFactory`, and strip eager sub-app collectors from `AssistOverlayViewModel`**

1. Implement `SubAppSnapshotLoader.kt` with `ensureDefaultSeeded()` (migrating `seedCuciMoneyIfNeeded()` + LinkKu default category seeding into reusable, `Mutex`-protected logic) and `loadContext()` on `Dispatchers.IO`.
2. Add `subAppContext: SubAppContextSnapshot?` + `fun invalidateSubAppContext()` (also clears `modulesSlice` & `modulesKey` so `RemPromptBuilder` rebuilds module context!) to `PromptTurnCache`.
3. Update `RemChatOrchestrator` to accept `subAppContextProvider: SubAppContextProvider`, remove the 6 sub-app fields from `OrchestratorSnapshot`, load `subCtx = resolveTurnSubAppContext(turnCache, subAppContextProvider)` at prompt build / search / action dispatch, and call `turnCache.invalidateSubAppContext()` whenever a write tool/tag mutates module data mid-turn (and reload fresh `subCtx` before final post-reply dispatch if mutated).
4. Expose `subAppSnapshotLoader` from `AsistenPipelineFactory.create(...)` and inject it into `RemChatOrchestrator`.
5. In `AssistOverlayViewModel.kt`: remove the 14 eager sub-app Room collectors & `@Suppress("UNCHECKED_CAST")`, and update its `buildOrchestratorSnapshot()` to match the slim `OrchestratorSnapshot`. (Temporarily keep `AsistenViewModel`'s `buildOrchestratorSnapshot()` matching the slim `OrchestratorSnapshot` too; Task 7 slices `AsistenViewModel`'s UI flows.)

- [ ] **Step 4: Run all `domain/asisten` tests and compile**

Run (in `android/`): `gradle :app:testDebugUnitTest :app:compileDebugKotlin --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/ android/app/src/main/java/com/ecosystemku/assistant/ui/assist/AssistOverlayViewModel.kt android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/SubAppSnapshotLoaderTest.kt
git commit -m "perf(asisten): add SubAppSnapshotLoader and remove eager module observers from AssistOverlayViewModel"
```

---

### Task 7: Slice 6 Module `StateFlow`s Out of `AsistenUiState` & Scope Collection in `MainActivity` + `AppsHubScreen`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt:280-295,1110-1318,3635-3660,3895-4215`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenSubAppActions.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenCuciMoneyActions.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenProductivityActions.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenLifeContentActions.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt:475-725`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/AppsHubScreen.kt:158-165`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/ui/asisten/SubAppSliceHelpersTest.kt`

**Interfaces:**
- Consumes: `SubAppSnapshotLoader` (Task 6).
- Produces:
  - `internal data class CuciMoneyPrimaryDbBundle(val books: List<CuciBookEntity>, val accounts: List<CuciAccountEntity>, val categories: List<CuciCategoryEntity>, val members: List<CuciMemberEntity>)` (replaces `List<Any>` + `@Suppress("UNCHECKED_CAST")`).
  - Independent `StateFlow`s on `AsistenViewModel` (each `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ...)`):
    - `val kronikEntriesState: StateFlow<List<KronikEntryEntity>>`
    - `val linkkuState: StateFlow<LinkkuUiState>`
    - `val cuciMoneyState: StateFlow<CuciMoneyUiState>`
    - `val idekuState: StateFlow<IdekuUiState>`
    - `val dailyOsState: StateFlow<DailyOsUiState>`
    - `val kontenKuState: StateFlow<KontenKuUiState>`
  - Prefs-backed `MutableStateFlow` triggers (`cuciPrefsFlow`, `dailyOsPrefsFlow`, `idekuPrefsFlow`, `linkkuPrefsFlow`) so `refresh*PrefsIntoState()` updates only that module's slice without touching `_uiState`.
  - Updated `SubAppActionDeps`: replaces `currentUiState: () -> AsistenUiState` with targeted getters (`currentCuciMoneyState`, `currentDailyOsState`, `currentIdekuState`, `currentLinkkuState`, `currentKontenKuState`).

- [ ] **Step 1: Write failing unit tests for typed `CuciMoneyPrimaryDbBundle` assembly & activeBookId resolution**

Create `SubAppSliceHelpersTest.kt` asserting:
```kotlin
@Test fun assembleCuciMoneyUiState_preservesValidBookAndFallsBackWhenDeleted() {
    val bundle = CuciMoneyPrimaryDbBundle(
        books = listOf(CuciBookEntity(id = 10L, name = "Bisnis")),
        accounts = emptyList(),
        categories = emptyList(),
        members = emptyList()
    )
    val prefs = CuciMoneyPrefsSnapshot(currentBookId = 999L, visibility = false)
    val state = SubAppSliceHelpers.assembleCuciMoneyState(bundle, emptyList(), emptyList(), emptyList(), prefs)
    assertEquals(10L, state.currentBookId)
    assertFalse(state.visibility)
}
```

- [ ] **Step 2: Run test to verify it fails**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.ui.asisten.SubAppSliceHelpersTest" --no-daemon`
Expected: FAIL (`CuciMoneyPrimaryDbBundle` / `SubAppSliceHelpers` unresolved).

- [ ] **Step 3: Slice the 6 module flows out of `AsistenUiState` and scope collection in `MainActivity` + `AppsHubScreen`**

1. Remove `kronikEntries`, `linkkuState`, `cuciMoneyState`, `idekuState`, `dailyOsState`, and `kontenKuState` from `AsistenUiState`.
2. In `AsistenViewModel.kt`, construct the 6 `StateFlow`s with `SharingStarted.WhileSubscribed(5_000)`, invoking `subAppSnapshotLoader.ensureDefaultSeeded()` inside `onStart` for `cuciMoneyState` & `linkkuState`, and using typed `CuciMoneyPrimaryDbBundle` (zero `@Suppress("UNCHECKED_CAST")`).
3. Update `buildStressTestSnapshot`, `DailyOs` reminder checks, and `KontenKu` AI helpers (`generateKontenHookVariations`, `repurposeKontenContent`, `planKontenWeeklySchedule`, `suggestKontenPillars`) in `AsistenViewModel.kt` to load fresh state via `subAppSnapshotLoader` / `kontenKuDao.getProfileOnce()` so they never depend on active UI flow collectors.
4. Update `SubAppActionDeps` and `AsistenCuciMoneyActions` / `AsistenProductivityActions` / `AsistenLifeContentActions` to read the dedicated module flows/prefs directly.
5. In `MainActivity.kt`, move `collectAsStateWithLifecycle()` for each of the 6 module `StateFlow`s inside `if (selectedTab == AppTab.APPS)` and each respective `if (showKronik)` / `if (showLinkku)` / `if (showCuciMoney)` / `if (showIdeku)` / `if (showDailyOs)` / `if (showKontenKu)` block.
6. In `AppsHubScreen.kt:159-161`, narrow `remember` keys to `remember(cuciMoneyState.books, cuciMoneyState.currentBookId)` for `cuciBook`, `remember(cuciMoneyState.books, cuciMoneyState.accounts, cuciMoneyState.currentBookId)` for `cuciBalance`, and `remember(cuciMoneyState.books, cuciMoneyState.transactions, cuciMoneyState.currentBookId)` for `cuciTodayExp`.

- [ ] **Step 4: Run full unit test suite and compile**

Run (in `android/`): `gradle :app:testDebugUnitTest :app:compileDebugKotlin --no-daemon`
Expected: PASS; grep `UNCHECKED_CAST` in `AsistenViewModel.kt` and `AssistOverlayViewModel.kt` returns 0 matches.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/ android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt android/app/src/main/java/com/ecosystemku/assistant/ui/apps/AppsHubScreen.kt android/app/src/test/java/com/ecosystemku/assistant/ui/asisten/SubAppSliceHelpersTest.kt
git commit -m "perf(state): slice 6 module StateFlows out of AsistenUiState with WhileSubscribed scoping"
```

---

### Task 8: Migrate `Canvas` Draw-Phase Allocations to `Modifier.drawWithCache`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyWalletCards.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyTabsSecondary.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kronik/KronikThemes.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsScreen.kt:1739-1810`

**Interfaces:**
- Consumes: Existing Composable signatures in `CuciMoneyWalletCards.kt`, `CuciMoneyTabsSecondary.kt`, `KronikThemes.kt`, and `ConsistencyTrendCanvas`.
- Produces: Identical public/internal signatures and 1:1 visual output, with `Spacer(modifier.drawWithCache { ... onDrawBehind { ... } })` replacing `Canvas(...)` blocks that previously allocated `Path()` or `Brush.*Gradient(...)` inside `DrawScope`.

- [ ] **Step 1: Inventory all draw-phase `Path()` / `Brush.*Gradient` allocations across the 4 files**

Run: `grep -rnE "Canvas\(|Path\(\)|Brush\.(linear|vertical|radial)Gradient" android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyWalletCards.kt android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyTabsSecondary.kt android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kronik/KronikThemes.kt android/app/src/main/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsScreen.kt`
Record every hit so none are missed.

- [ ] **Step 2: Migrate `CuciMoneyWalletCards.kt` and `CuciMoneyTabsSecondary.kt` to `Modifier.drawWithCache`**

Convert every `Canvas(...)` that builds `Path` or `Brush` to `Spacer(modifier = ....drawWithCache { /* build Paths & Brushes once per size/input change */ onDrawBehind { /* draw cached objects only */ } })`. For interactive charts where `selectedIdx` changes highlight dot/line without changing spline geometry, keep spline `Path`s and area `Brush`es cached by `(size, points)` and draw only the lightweight highlight circle/line dynamically.

- [ ] **Step 3: Migrate `KronikThemes.kt` and `DailyOsScreen.kt` (`ConsistencyTrendCanvas`) to `Modifier.drawWithCache`**

Convert all 10+ theme cover/paper texture `Canvas` composables in `KronikThemes.kt` and `ConsistencyTrendCanvas` in `DailyOsScreen.kt` to `Modifier.drawWithCache`, preserving all colors, alpha, stroke widths, and geometry 1:1.

- [ ] **Step 4: Verify zero draw-phase `Path()`/`Brush.*Gradient` allocations inside `onDrawBehind` & clean compile + tests**

Run:
1. Grep check confirming `drawWithCache` is used in all 4 files and no `Path()` / `Brush.*Gradient` remains inside `onDrawBehind { ... }`.
2. In `android/`: `gradle :app:testDebugUnitTest :app:compileDebugKotlin --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyWalletCards.kt android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyTabsSecondary.kt android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kronik/KronikThemes.kt android/app/src/main/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsScreen.kt
git commit -m "perf(ui): cache Canvas Path and Brush allocations with drawWithCache in CuciMoney, Kronik, and DailyOS"
```

---

### Task 9: Share Singleton `OkHttpClient` & Add Incremental Decryption Cache to `HesychViewModel`

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/network/AppHttpClient.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/hesych/HesychDecryptCache.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ChatSseClient.kt:75-86`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/hesych/HesychViewModel.kt:55-150,170-255,464-490,545-553`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/hesych/HesychDecryptCacheTest.kt`

**Interfaces:**
- Produces:
  - `object AppHttpClient { val shared: OkHttpClient }` (single shared `ConnectionPool` & `Dispatcher`).
  - `class HesychDecryptCache`:
    - `fun reconcile(rows: List<HesychItemEntity>, decrypt: (HesychItemEntity) -> HesychVaultItem?): List<HesychVaultItem>` (thread-safe via `synchronized(lock)`, reuses cached `HesychVaultItem` iff `cachedEntity == row`, evicts deleted IDs).
    - `fun clear()` (zeroes/clears map immediately).
    - `fun size(): Int` (for tests).

- [ ] **Step 1: Write the failing unit tests (including Review Focus #3: metadata change invalidation & lock clearing)**

Create `HesychDecryptCacheTest.kt`:
```kotlin
@Test fun reconcile_cachesUnchangedRowsAndOnlyDecryptsChangedOrNewRows() {
    val cache = HesychDecryptCache()
    var decryptCalls = 0
    val r1 = HesychItemEntity(id = 1L, title = "enc1", username = "u1", password = "p1")
    val r2 = HesychItemEntity(id = 2L, title = "enc2", username = "u2", password = "p2")
    val decrypt: (HesychItemEntity) -> HesychVaultItem = { row ->
        decryptCalls++
        HesychVaultItem(id = row.id, title = row.title, username = row.username, password = row.password, favorite = row.favorite)
    }
    cache.reconcile(listOf(r1, r2), decrypt)
    assertEquals(2, decryptCalls)

    // Review Focus #3: toggling favorite (metadata-only change) re-decrypts only r1, not r2
    val r1Fav = r1.copy(favorite = true)
    val out = cache.reconcile(listOf(r1Fav, r2), decrypt)
    assertEquals(3, decryptCalls)
    assertTrue(out.first { it.id == 1L }.favorite)

    // Deleted row evicted
    cache.reconcile(listOf(r1Fav), decrypt)
    assertEquals(1, cache.size())

    // Review Focus #3: clear() wipes all cached plaintext on lock()
    cache.clear()
    assertEquals(0, cache.size())
}
```

- [ ] **Step 2: Run test to verify it fails**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.hesych.HesychDecryptCacheTest" --no-daemon`
Expected: FAIL (`HesychDecryptCache` unresolved).

- [ ] **Step 3: Implement `AppHttpClient`, `HesychDecryptCache`, and wire into `ChatSseClient` + `HesychViewModel`**

1. Create `AppHttpClient.kt` holding `val shared: OkHttpClient = OkHttpClient.Builder().build()`.
2. Update `ChatSseClient.kt` (`httpClient` & `rawTestClient`) and `HesychViewModel.kt` (`httpClient`) to derive from `AppHttpClient.shared.newBuilder()...build()`.
3. Wire `private val decryptCache = HesychDecryptCache()` into `HesychViewModel.kt`:
   - Inside `dao.observeItems().collect`: if `dek != null`, call `decryptCache.reconcile(rows) { row -> runCatching { repo.decryptRow(dek, row) }.getOrNull() }` on `Dispatchers.Default`; if `dek == null`, call `decryptCache.clear()` and return `emptyList()`.
   - Call `decryptCache.clear()` in `lock()`, `onCleared()`, and right before assigning a fresh `activeDek` in `setupMasterPassword()`, `unlock()`, and `unlockWithBiometric()`.

- [ ] **Step 4: Run all Hesych tests and full unit test suite**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.hesych.*" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/network/AppHttpClient.kt android/app/src/main/java/com/ecosystemku/assistant/data/network/ChatSseClient.kt android/app/src/main/java/com/ecosystemku/assistant/data/hesych/HesychDecryptCache.kt android/app/src/main/java/com/ecosystemku/assistant/ui/apps/hesych/HesychViewModel.kt android/app/src/test/java/com/ecosystemku/assistant/data/hesych/HesychDecryptCacheTest.kt
git commit -m "perf(hesych,net): share singleton OkHttpClient pool and add incremental vault decrypt cache"
```

---

## Phase 3 — Modularisasi UI, Skalabilitas Query Riwayat, & Sinkronisasi Dokumentasi

### Task 10: Modularize Large `@Composable` Files (>500 LOC) Across 5 Modules

**Files:**
- Split `LinkKu` (`ui/apps/linkku/`): `LinkkuScreen.kt` -> `LinkkuScreen.kt` + `LinkkuComponents.kt` + `LinkkuDialogs.kt`
- Split `Daily OS` (`ui/apps/dailyos/`): `DailyOsScreen.kt` -> `DailyOsScreen.kt` + `DailyOsHabitTab.kt` + `DailyOsTodoTab.kt` + `DailyOsStatsTab.kt` + `DailyOsAiTab.kt`
- Split `CuciMoney+` (`ui/apps/cucimoney/`): extract sub-sections from `CuciMoneyTabsPrimary.kt`, `CuciMoneyTabsSecondary.kt`, `CuciMoneyTransactionModal.kt` into `CuciMoneyAccountModals.kt` and `CuciMoneyCharts.kt`
- Split `Kronik` (`ui/apps/kronik/`): `KronikScreen.kt` -> `KronikScreen.kt` + `KronikSpreadView.kt` + `KronikEditorView.kt`
- Split `KontenKu` (`ui/apps/kontenku/`): `KontenKuScreen.kt` & `KontenKuModals.kt` -> `KontenKuScreen.kt` + `KontenKuDapurTab.kt` + `KontenKuJadwalTab.kt` + `KontenKuProfilTab.kt` + `KontenKuEditorModals.kt` + `KontenKuAiModals.kt`

**Interfaces:**
- Preserves ALL public `*Screen(...)` entry-point signatures called by `MainActivity.kt` and all existing `internal` helpers tested by `CuciMoney*Test`, `DailyOs*Test`, `KronikChaptersTest`, `KontenKuHelpersTest`, and `LinkkuCryptoTest`.
- Target: major `@Composable` functions `< 300 LOC` with explicit narrow state parameters (no giant monolithic host holding unrelated tab/modal composition scopes).

- [ ] **Step 1: Split `LinkKu` and `Kronik` cleanly**

Extract `LinkkuComponents.kt` (drawer, top bar, filter chips, link card, thumbnail loader) and `LinkkuDialogs.kt` (add/edit link, settings, category managers, PIN dialogs, bottom sheet). Extract `KronikSpreadView.kt` (cover, spread, chapter list, cover picker) and `KronikEditorView.kt` (journal editor, mood sheet). Keep all visibility `internal` inside each package.

- [ ] **Step 2: Split `Daily OS` and `KontenKu` cleanly**

Extract `DailyOsHabitTab.kt`, `DailyOsTodoTab.kt`, `DailyOsStatsTab.kt`, `DailyOsAiTab.kt`. Extract `KontenKuDapurTab.kt`, `KontenKuJadwalTab.kt`, `KontenKuProfilTab.kt`, `KontenKuEditorModals.kt`, `KontenKuAiModals.kt`.

- [ ] **Step 3: Decompose `CuciMoney+` >500 LOC functions**

Break `BukuTabContent` (652L), `AddEditAccountModal` (519L), `AnalisisTabContent` (726L), and `AddEditTransactionModal` (714L) into focused sub-composables (`CuciMoneyAccountModals.kt`, `CuciMoneyCharts.kt`, plus focused section composables) while preserving every `Modifier.drawWithCache` migration from Task 8.

- [ ] **Step 4: Run full unit test suite, compile, and verify max Composable function length**

Run:
1. In `android/`: `gradle :app:testDebugUnitTest :app:compileDebugKotlin --no-daemon`
2. Python LOC scan confirming no top-level `@Composable` exceeds ~320 LOC in the 5 modularized packages.
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/apps/
git commit -m "refactor(ui): modularize >500 LOC sub-app screens into focused tab, modal, and component files"
```

---

### Task 11: `CuciMoney+` Indexed Full-History DAO Queries for All Historical Surfaces (Opsi 1A)

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/CuciMoneyDao.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyModels.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenCuciMoneyActions.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyTabsPrimary.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyAccountModals.kt` (from Task 10)
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyTabsSecondary.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyHistoryAggregationTest.kt`

**Interfaces:**
- Consumes: Room `v23` indexes on `cuci_transactions` (`["bookId", "date", "createdAt"]`, `["bookId", "accountId", "date"]`, `["bookId", "categoryId"]`).
- Produces:
  - New `CuciMoneyDao` queries:
    - `fun observeTransactionsForBookSince(bookId: Long, minDate: String): Flow<List<CuciTransactionEntity>>` (windowed active-book state flow, e.g., rolling 90 days / current quarter)
    - `suspend fun getTransactionsByBookAndDateRange(bookId: Long, startDate: String, endDate: String): List<CuciTransactionEntity>`
    - `suspend fun getTransactionsByAccountAndDateRange(bookId: Long, accountId: Long, startDate: String, endDate: String): List<CuciTransactionEntity>`
    - `suspend fun getTransactionsByBookCategoryAndDateRange(bookId: Long, categoryId: Long, direction: String, startDate: String?, endDate: String?): List<CuciTransactionEntity>`
    - `suspend fun searchTransactionsInBook(bookId: Long, query: String, limit: Int = 200): List<CuciTransactionEntity>` (joins/matches title + optional category/account IDs passed from UI)
    - `suspend fun countTransactionsByBook(bookId: Long): Int`
    - `suspend fun countTransactionsByCategoryInBook(bookId: Long): List<CuciCategoryCountRow>` (`data class CuciCategoryCountRow(val categoryId: Long, val count: Int)`)
    - `suspend fun getTransactionsByBookAll(bookId: Long): List<CuciTransactionEntity>` (for `Analisis ALL` / full export)
  - Pure helper `CuciMoneyHistoryHelpers.computeAccountSixMonthCurve(currentBalance: Long, accountId: Long, transactionsThroughToday: List<CuciTransactionEntity>, referenceMonth: YearMonth): List<Pair<YearMonth, Long>>` (reconstructs backward from `currentBalance` using all transactions from curve start through today).
  - Query callbacks added on `CuciMoneyActions` (`onLoadBookDateRange`, `onLoadAccountHistoryThroughToday`, `onLoadCategoryTransactions`, `onSearchBookTransactions`, `onLoadBookTransactionCount`, `onLoadCategoryUsageCounts`, `onLoadAllBookTransactions`).

- [ ] **Step 1: Write failing unit tests (including Review Focus #5: 6-month running balance curve accuracy)**

Create `CuciMoneyHistoryAggregationTest.kt`:
```kotlin
@Test fun computeAccountSixMonthCurve_staysExactWhenViewingPastMonthWithNewerTransactions() {
    // Review Focus #5: currentBalance=1_000_000 today (2026-12); +200k in 2026-12, -300k in 2026-11
    // End of 2026-11 balance MUST be 800_000, end of 2026-10 MUST be 1_100_000
    val trxs = listOf(
        CuciTransactionEntity(id = 1L, bookId = 1L, title = "Gaji", amount = 200_000L, direction = "in", categoryId = 1L, accountId = 5L, date = "2026-12-05"),
        CuciTransactionEntity(id = 2L, bookId = 1L, title = "Belanja", amount = 300_000L, direction = "out", categoryId = 2L, accountId = 5L, date = "2026-11-10")
    )
    val curve = CuciMoneyHistoryHelpers.computeAccountSixMonthCurve(
        currentBalance = 1_000_000L,
        accountId = 5L,
        transactionsThroughToday = trxs,
        referenceMonth = YearMonth.of(2026, 11)
    )
    assertEquals(6, curve.size)
    assertEquals(800_000L, curve.last().second) // 2026-11 end balance
    assertEquals(1_100_000L, curve[curve.size - 2].second) // 2026-10 end balance
}
@Test fun computeWindowStartDate_coversAtLeast90DaysAnchoredToMonthStart() {
    assertEquals("2026-09-01", CuciMoneyHistoryHelpers.computeWindowStartDate(LocalDate.of(2026, 12, 25)))
}
```

- [ ] **Step 2: Run test to verify it fails**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHistoryAggregationTest" --no-daemon`
Expected: FAIL (`CuciMoneyHistoryHelpers` unresolved).

- [ ] **Step 3: Implement indexed `CuciMoneyDao` queries, scope default flow, and wire all 6 historical surfaces**

1. Add the indexed queries and `CuciCategoryCountRow` to `CuciMoneyDao.kt`.
2. In `AsistenViewModel.kt`, drive `cuciMoneyState`'s default transactions flow via `cuciPrefsFlow.map { it.currentBookId }.distinctUntilChanged().flatMapLatest { bookId -> cuciMoneyDao.observeTransactionsForBookSince(bookId, defaultWindowStartDate) }` (keeping `SubAppSnapshotLoader` loading full/recent data needed by Rem & Stress Test independently).
3. Wire all new callbacks in `CuciMoneyModels.kt` (`CuciMoneyActions`) and `AsistenCuciMoneyActions.kt`.
4. Update every historical surface via `LaunchedEffect` keyed on `(bookId, period/month/year/query, mutationTick)` so it reads indexed full history directly from Room:
   - `BukuTabContent`: loads exact `[monthStart..monthEnd]` (plus `activeBudget.startDate..endDate` if custom budget range extends outside month) when stepping outside the default window.
   - `AccountDetailModal`: loads `onLoadAccountHistoryThroughToday(bookId, account.id, sixMonthStartDate)` so the 6-month backward balance curve & month stepper are always 100% accurate.
   - `AnalisisTabContent`, `CategoryTransactionsModal`, `BudgetDetailSheet`: load exact 6-month (`MONTH`), 12-month (`YEAR`), or full book (`ALL`) transactions via indexed DAO.
   - `SearchTransactionsModal`: executes `onSearchBookTransactions` across the full active book (debounced 200 ms, matching title, category name, and account name).
   - `LainnyaTabContent` & `CategoryModal`: use `onLoadBookTransactionCount` and `onLoadCategoryUsageCounts`.
   - Confirm Export CSV and Backup/Restore JSON read full data via `cuciMoneyDao.getAllTransactions()` directly.

- [ ] **Step 4: Run all CuciMoney unit tests and compile**

Run (in `android/`): `gradle :app:testDebugUnitTest :app:compileDebugKotlin --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/local/CuciMoneyDao.kt android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/ android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenCuciMoneyActions.kt android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt android/app/src/test/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyHistoryAggregationTest.kt
git commit -m "perf(cucimoney): window default flow and add indexed full-history DAO queries for all historical surfaces"
```

---

### Task 12: `Kronik` Quarter-Boundary Chronological Pagination with Global `Bab`/`Hal.` Numbering (Opsi 2A)

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/KronikDao.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kronik/KronikModels.kt:220-276`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kronik/KronikScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kronik/KronikSpreadView.kt` (from Task 10)
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/AppsHubScreen.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/ui/apps/kronik/KronikChaptersTest.kt`

**Interfaces:**
- Consumes: Room `v23` index `index_kronik_entries_isArchived_date` on `kronik_entries`; replaces `AsistenViewModel.kronikEntriesState` (from Task 7) with `AsistenViewModel.kronikWindowState`.
- Produces:
  - `data class KronikDateMetaRow(val date: String, val createdAt: String)`
  - New `KronikDao` queries:
    - `@Query("SELECT date, createdAt FROM kronik_entries WHERE isArchived = 0 ORDER BY date DESC") fun observeVisibleDateMeta(): Flow<List<KronikDateMetaRow>>`
    - `@Query("SELECT * FROM kronik_entries WHERE isArchived = 0 AND date >= :minDate ORDER BY date DESC, updatedAt DESC") fun observeVisibleEntriesFromDate(minDate: String): Flow<List<KronikEntryEntity>>`
  - `data class KronikWindowPlan(val cutoffDate: String, val totalChapters: Int, val totalPages: Int, val startChapterIndex: Int, val startPageNumber: Int, val hasOlderQuarters: Boolean)`
  - `data class KronikWindowUiState(val entries: List<KronikEntryEntity> = emptyList(), val totalChapters: Int = 0, val totalPages: Int = 0, val startChapterIndex: Int = 0, val startPageNumber: Int = 1, val hasOlderQuarters: Boolean = false)`
  - `KronikHelpers.computeGlobalQuarterWindow(allMeta: List<KronikDateMetaRow>, minEntries: Int = 200, extraQuarters: Int = 0, fallbackDate: LocalDate = LocalDate.now()): KronikWindowPlan`
  - Extended `KronikHelpers.groupEntriesIntoChapters(entries: List<KronikEntryEntity>, fallbackDate: LocalDate = LocalDate.now(), startChapterIndex: Int = 0, startPageNumber: Int = 1): List<KronikChapter>`
  - `AsistenViewModel.kronikWindowState: StateFlow<KronikWindowUiState>` + `fun loadMoreKronikQuarters()`.

- [ ] **Step 1: Write failing unit tests (including Review Focus #4: old pinned entry + stable global `Bab`/`Hal.` numbering)**

Extend `KronikChaptersTest.kt`:
```kotlin
@Test fun computeGlobalQuarterWindow_preservesGlobalBabAndPageNumbersAndNeverSplitsOldPinnedQuarter() {
    // Review Focus #4: 2024-Q1(10), 2025-Q1..Q4(40 each = 160), 2026-Q1(50) => 220 entries, 6 quarters
    val meta = buildList {
        repeat(10) { add(KronikDateMetaRow("2024-02-10", "2024-02-10T08:00:00")) }
        listOf("2025-01-15", "2025-04-15", "2025-07-15", "2025-10-15").forEach { d ->
            repeat(40) { add(KronikDateMetaRow(d, "${d}T08:00:00")) }
        }
        repeat(50) { add(KronikDateMetaRow("2026-02-01", "2026-02-01T08:00:00")) }
    }
    val initial = KronikHelpers.computeGlobalQuarterWindow(meta, minEntries = 50, extraQuarters = 0)
    assertEquals("2026-01-01", initial.cutoffDate)
    assertEquals(6, initial.totalChapters)
    assertEquals(220, initial.totalPages)
    assertEquals(5, initial.startChapterIndex)
    assertEquals(171, initial.startPageNumber)
    assertTrue(initial.hasOlderQuarters)

    val expanded = KronikHelpers.computeGlobalQuarterWindow(meta, minEntries = 50, extraQuarters = 1)
    assertEquals("2025-10-01", expanded.cutoffDate)
    assertEquals(4, expanded.startChapterIndex)
    assertEquals(131, expanded.startPageNumber)
    assertTrue(expanded.hasOlderQuarters)
}
@Test fun groupEntriesIntoChapters_appliesStartChapterIndexAndStartPageNumber() {
    val q1 = listOf(KronikEntryEntity(id = "a", date = "2026-02-01", title = "T1"))
    val chapters = KronikHelpers.groupEntriesIntoChapters(q1, startChapterIndex = 5, startPageNumber = 171)
    assertEquals(1, chapters.size)
    assertEquals("VI", chapters[0].romanNumeral)
    assertEquals(171, chapters[0].startPageNumber)
}
```

- [ ] **Step 2: Run test to verify it fails**

Run (in `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.ui.apps.kronik.KronikChaptersTest" --no-daemon`
Expected: FAIL (`computeGlobalQuarterWindow` / offset params unresolved).

- [ ] **Step 3: Implement `KronikDao` date-meta & cutoff queries, `KronikHelpers` window planner, and wire `KronikScreen` + `AsistenViewModel`**

1. Add `KronikDateMetaRow`, `observeVisibleDateMeta()`, and `observeVisibleEntriesFromDate(minDate)` to `KronikDao.kt`. Keep `getVisibleEntries(limit)` untouched for `RemPromptBuilder`/`ProactiveCheckWorker`.
2. Implement `KronikHelpers.computeGlobalQuarterWindow(...)` grouping `allMeta` by `(year, quarterIndex)` oldest-first to calculate exact `totalChapters`, `totalPages`, cutoff ISO date (`YYYY-MM-01` of earliest included quarter), `startChapterIndex`, `startPageNumber`, and `hasOlderQuarters`.
3. Extend `groupEntriesIntoChapters(...)` with default parameters `startChapterIndex = 0`, `startPageNumber = 1` (backward compatible).
4. In `AsistenViewModel.kt`, add `private val kronikExtraQuarters = MutableStateFlow(0)` and `fun loadMoreKronikQuarters()`, build `kronikWindowState: StateFlow<KronikWindowUiState>` via `combine(kronikDao.observeVisibleDateMeta(), kronikExtraQuarters)` -> `flatMapLatest` calling `kronikDao.observeVisibleEntriesFromDate(plan.cutoffDate)` (or `flowOf(emptyList())` when empty), scoped with `SharingStarted.WhileSubscribed(5_000)`.
5. Update `KronikScreen` / `KronikSpreadView` and `MainActivity.kt` to consume `kronikWindowState`, pass `startChapterIndex` & `startPageNumber` into `groupEntriesIntoChapters`, display global `totalChapters` & `totalPages` in the header, and show a *"Muat bab lebih lama"* button at the bottom of the chapter list when `hasOlderQuarters == true`. Update `AppsHubScreen` to read latest entry + `totalPages` cleanly.

- [ ] **Step 4: Run all Kronik & full unit tests**

Run (in `android/`): `gradle :app:testDebugUnitTest :app:compileDebugKotlin --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/local/KronikDao.kt android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kronik/ android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt android/app/src/main/java/com/ecosystemku/assistant/ui/apps/AppsHubScreen.kt android/app/src/test/java/com/ecosystemku/assistant/ui/apps/kronik/KronikChaptersTest.kt
git commit -m "perf(kronik): paginate chronologically by quarter with stable global Bab and page numbering"
```

---

### Task 13: Final Verification Gate & `README.md` Documentation Sync

**Files:**
- Modify: `README.md` (Section 4, Section 5 Room `v23`, Section 6 Project Structure, Section 8 Test Status)

**Interfaces:**
- Consumes: All completed artifacts from Tasks 1–12.
- Produces: Synchronized `README.md` and verified green build/test gate across the entire branch.

- [ ] **Step 1: Update `README.md` to reflect all 3 optimization phases**

Update Room version mentions (`v22` -> `v23` + 13 secondary B-tree indexes across 6 sub-app modules), document `SubAppSnapshotLoader`, sliced `StateFlow` architecture, `LinkkuMetaClient` SSRF/downsampling/8 MiB cache hardening, `SafFileIo` background disk I/O, `drawWithCache` Canvas rendering, `AppHttpClient` + `HesychDecryptCache`, modularized sub-app UI files, `CuciMoney+` indexed full-history DAO queries, and `Kronik` quarter-boundary pagination with global numbering.

- [ ] **Step 2: Run full end-to-end verification suite**

Run (in `android/`):
```bash
gradle :app:testDebugUnitTest :app:assembleDebug :app:compileDebugAndroidTestKotlin --no-daemon --stacktrace
```
Expected: All JVM unit tests PASS (0 failures, 0 skipped regressions), Debug APK builds cleanly, and `androidTest` migration tests compile cleanly.

- [ ] **Step 3: Audit git diff & anti-goals checklist**

Verify:
- `git diff --stat main` matches only planned files; zero temporary/untracked files left behind.
- Zero new dependencies in `libs.versions.toml` / `build.gradle.kts`.
- Zero `@Suppress("UNCHECKED_CAST")` in `AsistenViewModel.kt` and `AssistOverlayViewModel.kt`.
- Zero direct `openInputStream`/`openOutputStream` outside `SafFileIo.kt` and `HesychExtraSheets.kt`.

- [ ] **Step 4: Commit documentation sync**

```bash
git add README.md
git commit -m "docs: sync README with Room v23 indexes and 3-phase sub-app module optimizations"
```
