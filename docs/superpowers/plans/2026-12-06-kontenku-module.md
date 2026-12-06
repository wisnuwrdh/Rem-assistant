# KontenKu Module Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Membangun modul native **KontenKu** (Studio Strategi & Produksi Konten) dengan 3 tab (`Dapur Konten`, `Jadwal`, `Profil & Catatan`), integrasi penuh ke chat/suara/vision Asisten Rem, penyimpanan Room SQLite + FTS4, backup ZIP v3, dan jembatan lintas modul (`IdeKu`, `LinkKu`, `Daily OS`).

**Architecture:** `KontenKuEntities`, `KontenKuDao`, dan `AssistantDatabase` (`v21`) menyimpan profil Brand IQ, item produksi konten (beserta indeks `content_items_fts`), dan Bank Hook secara lokal. `KontenKuScreen`/`KontenKuModals` dijalankan sebagai sub-app Compose dari `AppsHubScreen`, sementara `RemPromptBuilder`, `kontenku-strategist.md`, `LocalArchiveSearchEngine`, `ToolCallMapper`, `SseTagParser`, dan `RemActionDispatcher` menghubungkan modul ke chat/suara/vision Rem (termasuk *navigation handoff* ke `AsistenScreen`). Fitur AI in-app (*3 Variasi Pembuka*, *Repurpose*, *AI Schedule Planner*, saran *Pilar*) memakai `KontenKuAiClient` melalui `DirectLlmClient` + `ApiKeyStore` tanpa proxy eksternal.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Room SQLite + FTS4 (`KSP`), Kotlinx Serialization, Coroutines/StateFlow, `DirectLlmClient` (BYOK), JUnit4.

**Spec:** [`docs/superpowers/specs/2026-12-06-kontenku-module-design.md`](../specs/2026-12-06-kontenku-module-design.md)

## Global Constraints

- `AssistantDatabase` naik dari `version = 20` ke `version = 21` dengan `MIGRATION_20_21` non-destruktif; tidak ada migrasi lain yang merusak data sub-app lama.
- Tidak ada API key atau konfigurasi AI terpisah di dalam modul KontenKu; seluruh panggilan AI memakai `ApiKeyStore` dan `DirectLlmClient`.
- Tidak ada OAuth/sync API TikTok, Instagram, maupun Threads atau endpoint Vercel; evaluasi insight memakai *screenshot* via chat Rem utama (`VisionPayloadHelper`).
- Mode **Chat Temporary (`isReadOnlyTemporary == true`)** tetap ketat *read-only*: tidak mengeksekusi `manage_konten` / `[KONTEN:...]` dan tidak menulis ke `KontenKuDao`.
- Semua fitur AI in-app (*3 Variasi Pembuka*, *Repurpose*, *Bantu Atur Jadwal*, saran *Pilar*) menerapkan *human-in-the-loop* (preview + konfirmasi pengguna sebelum menyimpan).
- Pertahankan komentar/docstring yang tidak terkait perubahan, serta perbarui `README.md` pada langkah akhir.

## Review Focus

- Tag `[KONTEN:ADD_DRAFT|...]` atau tool `manage_konten` saat `isReadOnlyTemporary == true` wajib diblokir oleh `RemChatOrchestrator` dan tidak pernah mengubah `KontenKuDao`.
- Perintah `[KONTEN:SET_STATUS|...]` / `[KONTEN:EDIT_DRAFT|...]` / `[KONTEN:SCHEDULE|...]` yang cocok dengan lebih dari satu item konten harus menghasilkan `TargetResolution.Ambiguous` beserta daftar kandidat, bukan menebak satu item.
- Mengimpor backup ZIP v3 lama tanpa `kontenku.json` tidak boleh gagal atau melempar exception; `merge`/`replace` tetap sukses untuk seluruh modul lain.
- Nilai `funnel`, `stage`, atau `patternType` yang tidak dikenal dari data lama/LLM wajib terpetakan aman ke nilai default (`TOFU`, `IDEA`, `Lainnya`) dan item tanpa `scheduledDate` tidak masuk perhitungan kalender mingguan.
- Kueri `[SEARCH:konten|...]` berisi tanda baca khusus FTS4 atau string kosong tidak boleh melempar `SQLiteException` dan mengembalikan fallback daftar item terbaru secara aman.

---

### File Structure

- **Data & Backup:**
  - Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kontenku/KontenKuModels.kt` — Enum (`KontenKuTab`, `ContentStage`, `ContentFunnel`, `HookPattern`), DTO terstruktur (`ContentPersonaDto`, `ContentCtaTemplateDto`, `ContentReviewEntryDto`, `KontenKuBackupWrapperDto`), `KontenKuUiState`, `KontenKuActions`, dan helper murni (`KontenKuHelpers`).
  - Create: `android/app/src/main/java/com/ecosystemku/assistant/data/local/KontenKuEntities.kt` — `ContentProfileEntity`, `ContentItemEntity`, `ContentHookEntity`.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/FtsEntities.kt` — Tambah `ContentItemFtsEntity`.
  - Create: `android/app/src/main/java/com/ecosystemku/assistant/data/local/KontenKuDao.kt` — DAO Room untuk profil, item, hook, dan query `MATCH` FTS4.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/AssistantDatabase.kt` — Tambah entities, `kontenKuDao()`, `version = 21`, dan `MIGRATION_20_21`.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/backup/EcosystemBackupRepository.kt` — Tambah serialize/deserialize `kontenku.json` pada export & import (Merge/Replace).
- **Skill, Search, Tag, Tool Calling, & AI Client:**
  - Create: `android/app/src/main/assets/skills/kontenku-strategist.md` — Built-in skill untuk *Voice-to-Script*, bedah *screenshot* insight, dan *AI Voice Matching*.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/skills/RemSkillRegistry.kt` — Tambah `SKILL_KONTENKU_STRATEGIST` ke `BUILTIN_IDS`, `SKILL_TITLES`, dan matcher kontekstual.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt` — Tambah `KONTEN_REGEX`, `KontenChatAction`, `kontenActions` di `ParsedFinal`, serta dukung `[OPEN:kontenku]`.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt` — Tambah `manage_konten` di `ALL_TOOLS` dan `"konten"` di enum scope `search_archive`.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallMapper.kt` — Map `manage_konten` ke `KontenChatAction` dan merge ke `ParsedFinal`.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/LocalArchiveSearchEngine.kt` — Dukung `scope == "konten"`.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemActionDispatcher.kt` — Eksekusi `KontenChatAction` + `TargetResolution` anti-ambiguitas.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt` — Tambah `FocusDomain.KONTEN`, `kontenKuState` di `PromptBuildRequest`, selective context, dan aturan tag `[KONTEN:...]` di `BASE_SYSTEM_PROMPT`.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt` — Pastikan `kontenActions` termasuk mutasi yang diblokir saat `isReadOnlyTemporary == true`.
  - Create: `android/app/src/main/java/com/ecosystemku/assistant/data/network/KontenKuAiClient.kt` — Client AI in-app (`generateHookVariations`, `repurposeContent`, `planWeeklySchedule`, `suggestPillars`).
- **UI & Wiring:**
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/theme/Color.kt` — Tambah `AppKontenKu`.
  - Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kontenku/KontenKuScreen.kt` — Layar 3 tab (`Dapur Konten`, `Jadwal`, `Profil & Catatan`).
  - Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kontenku/KontenKuModals.kt` — Sheet editor item, preview *3 Variasi Pembuka*, *Repurpose*, *AI Schedule Planner*, editor *Brand IQ*, *Bank Hook*, dan *Review*.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/AppsHubScreen.kt` — Tambah kartu modul `KontenKu`.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/ideku/IdekuScreen.kt` & `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/linkku/LinkkuScreen.kt` — Tambah aksi jembatan opsional ke `KontenKu` / `Bank Hook`.
  - Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt` & `MainActivity.kt` — Wiring `kontenKuState`, `createKontenKuActions()`, *navigation handoff* (`startKontenHandoffSession`), `showKontenKu`, dan `[OPEN:kontenku]`.
  - Modify: `README.md` — Sinkronisasi dokumentasi skema DB v21, modul `KontenKu`, dan skill baru.

---

### Task 1: Model Domain KontenKu, Entity Room, FTS4, DAO, & Migrasi DB v21

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kontenku/KontenKuModels.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/local/KontenKuEntities.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/FtsEntities.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/local/KontenKuDao.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/local/AssistantDatabase.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/ui/apps/kontenku/KontenKuHelpersTest.kt`

**Interfaces:**
- Produces in `KontenKuModels.kt`:
  - `enum class KontenKuTab { DAPUR, JADWAL, PROFIL }`
  - `enum class ContentStage(val key: String, val label: String)` (`IDEA`, `SCRIPTING`, `READY`, `PUBLISHED`)
  - `enum class ContentFunnel(val key: String, val label: String)` (`TOFU`, `MOFU`, `BOFU`)
  - `enum class HookPattern(val key: String, val label: String)` (`CURIOSITY`, `CONTRARIAN`, `PAIN_POINT`, `STORY`, `OTHER`)
  - `data class ContentPersonaDto(val id: String, val name: String, val ageRange: String = "", val painPoints: List<String> = emptyList(), val favoriteWords: String = "")`
  - `data class ContentCtaTemplateDto(val id: String, val label: String, val funnel: String = "BOFU", val text: String)`
  - `data class ContentReviewEntryDto(val date: String, val kept: List<String> = emptyList(), val stopped: List<String> = emptyList(), val iterate: List<String> = emptyList(), val summary: String = "")`
  - `data class KontenKuUiState(val profile: ContentProfileEntity = ContentProfileEntity(), val items: List<ContentItemEntity> = emptyList(), val hooks: List<ContentHookEntity> = emptyList())`
  - `object KontenKuHelpers` (`weeklyFunnelCounts`, `weeklyPillarCounts`, `weekRangeDates`, `decodePillars`, `encodePillars`, `decodePersonas`, `encodePersonas`, `decodeCtas`, `encodeCtas`, `decodeReviews`, `encodeReviews`)
- Produces in `KontenKuDao.kt`:
  - `observeProfile()`, `getProfileOnce()`, `upsertProfile(profile: ContentProfileEntity)`
  - `observeItems()`, `getAllItemsOnce()`, `getItemById(id: Long)`, `insertItem(item: ContentItemEntity): Long`, `updateItem(item: ContentItemEntity)`, `deleteItemById(id: Long)`, `searchItemsFts(ftsQuery: String, limit: Int = 25)`
  - `observeHooks()`, `getAllHooksOnce()`, `insertHook(hook: ContentHookEntity): Long`, `deleteHookById(id: Long)`

- [ ] **Step 1: Write failing unit tests for `KontenKuHelpers` and enum fallbacks**

Di `android/app/src/test/java/com/ecosystemku/assistant/ui/apps/kontenku/KontenKuHelpersTest.kt`:
```kotlin
package com.ecosystemku.assistant.ui.apps.kontenku

import com.ecosystemku.assistant.data.local.ContentItemEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class KontenKuHelpersTest {
    @Test
    fun enumFromKeyFallsBackSafelyOnUnknownValues() {
        assertEquals(ContentStage.IDEA, ContentStage.fromKey("invalid_stage"))
        assertEquals(ContentStage.READY, ContentStage.fromKey("ready"))
        assertEquals(ContentFunnel.TOFU, ContentFunnel.fromKey(""))
        assertEquals(ContentFunnel.BOFU, ContentFunnel.fromKey("bofu"))
        assertEquals(HookPattern.OTHER, HookPattern.fromKey("unknown"))
    }

    @Test
    fun weeklyFunnelCountsIgnoresUnscheduledAndOutOfRangeItems() {
        val items = listOf(
            ContentItemEntity(id = 1, title = "A", funnel = "TOFU", scheduledDate = "2026-12-07"),
            ContentItemEntity(id = 2, title = "B", funnel = "BOFU", scheduledDate = "2026-12-13"),
            ContentItemEntity(id = 3, title = "C", funnel = "MOFU", scheduledDate = ""),
            ContentItemEntity(id = 4, title = "D", funnel = "MOFU", scheduledDate = "2026-12-14")
        )
        val counts = KontenKuHelpers.weeklyFunnelCounts(items, weekStartDate = "2026-12-07")
        assertEquals(1, counts[ContentFunnel.TOFU])
        assertEquals(0, counts[ContentFunnel.MOFU])
        assertEquals(1, counts[ContentFunnel.BOFU])
    }
}
```

- [ ] **Step 2: Run unit test to verify it fails**

Run (from `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.ui.apps.kontenku.KontenKuHelpersTest" --no-daemon`
Expected: FAIL with unresolved reference `KontenKuHelpers` / `ContentItemEntity`.

- [ ] **Step 3: Create `KontenKuEntities.kt`, `KontenKuModels.kt`, and update `FtsEntities.kt`**

Implement `ContentProfileEntity` (`tableName = "content_profiles"`), `ContentItemEntity` (`tableName = "content_items"`), `ContentHookEntity` (`tableName = "content_hooks"`), dan `ContentItemFtsEntity` (`@Fts4(contentEntity = ContentItemEntity::class)` di `FtsEntities.kt`), serta `KontenKuModels.kt` dengan helper JSON codecs (`ignoreUnknownKeys = true`) dan `weeklyFunnelCounts` / `weeklyPillarCounts` yang memfilter tanggal dalam `[weekStartDate, weekStartDate + 6 hari]`.

- [ ] **Step 4: Create `KontenKuDao.kt` and update `AssistantDatabase.kt` (`version = 21`, `MIGRATION_20_21`)**

Tambahkan `MIGRATION_20_21` di `AssistantDatabase.kt` yang membuat `content_profiles`, `content_items`, `content_hooks`, virtual table `content_items_fts`, dan 4 trigger sinkronisasi FTS4 (`BEFORE UPDATE`, `BEFORE DELETE`, `AFTER UPDATE`, `AFTER INSERT`) identik dengan pola `MIGRATION_19_20`, lalu daftarkan ke `.addMigrations(...)` dan `abstract fun kontenKuDao(): KontenKuDao`.

- [ ] **Step 5: Run unit tests to verify they pass**

Run (from `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.ui.apps.kontenku.KontenKuHelpersTest" --no-daemon`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kontenku/KontenKuModels.kt \
  android/app/src/main/java/com/ecosystemku/assistant/data/local/KontenKuEntities.kt \
  android/app/src/main/java/com/ecosystemku/assistant/data/local/FtsEntities.kt \
  android/app/src/main/java/com/ecosystemku/assistant/data/local/KontenKuDao.kt \
  android/app/src/main/java/com/ecosystemku/assistant/data/local/AssistantDatabase.kt \
  android/app/src/test/java/com/ecosystemku/assistant/ui/apps/kontenku/KontenKuHelpersTest.kt
git commit -m "feat(kontenku): add Room entities, FTS4 index, DAO, and v21 migration"
```

---

### Task 2: Backup & Restore ZIP v3 (`EcosystemBackupRepository`)

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/backup/EcosystemBackupRepository.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/backup/KontenKuBackupCodecTest.kt`

**Interfaces:**
- Consumes: `KontenKuModels.kt`, `KontenKuEntities.kt`, `KontenKuDao.kt`
- Produces in `EcosystemBackupRepository.kt` (atau helper internal `KontenKuBackupCodec`):
  - `encodeKontenKuBackup(profile: ContentProfileEntity?, items: List<ContentItemEntity>, hooks: List<ContentHookEntity>): String`
  - `decodeKontenKuBackup(rawJson: String): KontenKuBackupWrapperDto`
  - Export entry `kontenku.json` di ZIP v3 + import `Merge` & `Replace` yang aman bila `kontenku.json` tidak ada.

- [ ] **Step 1: Write failing unit tests for backup encode/decode and missing-entry backward compatibility**

Di `KontenKuBackupCodecTest.kt`, uji:
1. Round-trip `encodeKontenKuBackup` $\rightarrow$ `decodeKontenKuBackup` mempertahankan `profile`, `items`, dan `hooks`.
2. `decodeKontenKuBackup` pada JSON kosong / field parsial tidak melempar exception dan mengembalikan wrapper default kosong.

- [ ] **Step 2: Run test to verify it fails**

Run (from `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.backup.KontenKuBackupCodecTest" --no-daemon`
Expected: FAIL with unresolved reference.

- [ ] **Step 3: Implement `KontenKuBackupWrapperDto` codec and wire `kontenku.json` into `EcosystemBackupRepository.kt`**

Pada export: tulis `kontenku.json` ke ZIP output stream. Pada import `REPLACE`: hapus data `content_profiles`, `content_items`, `content_hooks` hanya jika entry `kontenku.json` ada (atau reset bila `Replace` penuh sesuai pola modul lain, tanpa crash jika arsip v3 lama tidak menyertakan `kontenku.json`). Pada import `MERGE`: gabung item/hook non-duplikat (berdasarkan `title + platform + createdAt` / `hookText`) dan isi `ContentProfileEntity` jika masih kosong.

- [ ] **Step 4: Run test to verify it passes**

Run (from `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.backup.KontenKuBackupCodecTest" --no-daemon`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/backup/EcosystemBackupRepository.kt \
  android/app/src/test/java/com/ecosystemku/assistant/data/backup/KontenKuBackupCodecTest.kt
git commit -m "feat(kontenku): include kontenku.json in Ecosystem ZIP v3 backup/restore"
```

---

### Task 3: Built-in Skill `kontenku-strategist`, Selective Prompting, & Search Engine (`scope = "konten"`)

**Files:**
- Create: `android/app/src/main/assets/skills/kontenku-strategist.md`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/skills/RemSkillRegistry.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/LocalArchiveSearchEngine.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/skills/RemSkillRegistryTest.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/KontenKuSearchEngineTest.kt`

**Interfaces:**
- Produces in `RemSkillSelector`: `const val SKILL_KONTENKU_STRATEGIST = "kontenku-strategist"` di `BUILTIN_IDS` & `SKILL_TITLES`.
- Produces in `RemPromptBuilder`: `FocusDomain.KONTEN` dan field `val kontenKuState: KontenKuUiState = KontenKuUiState()` di `PromptBuildRequest`.
- Produces in `LocalArchiveSearchEngine`: branch `scope == "konten"` yang aman terhadap query kosong dan simbol FTS4.

- [ ] **Step 1: Write failing unit tests for skill selection and safe FTS4 `konten` search**

Tambahkan test di `RemSkillRegistryTest.kt` bahwa pesan `"Rem, buatin hook reels tiktok tentang atur gaji"` memilih `SKILL_KONTENKU_STRATEGIST`, dan di `KontenKuSearchEngineTest.kt` bahwa helper pencarian `konten` dengan query kosong atau karakter khusus (`"hook! (gaji)?"`) tidak crash dan memprioritaskan judul/pilar/hook yang cocok via `HybridSearchScorer`.

- [ ] **Step 2: Run tests to verify they fail**

Run (from `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.skills.RemSkillRegistryTest" --tests "com.ecosystemku.assistant.domain.asisten.KontenKuSearchEngineTest" --no-daemon`
Expected: FAIL with missing `SKILL_KONTENKU_STRATEGIST` / search helper.

- [ ] **Step 3: Create `assets/skills/kontenku-strategist.md` and wire `RemSkillRegistry`, `RemPromptBuilder`, & `LocalArchiveSearchEngine`**

1. Tulis `kontenku-strategist.md` (< 2.200 karakter) mencakup frontmatter (`triggers`, `modules: [kontenku, ideku, linkku, dailyos]`) dan instruksi jelas untuk: *Voice-to-Script* (3 opsi pembuka + isi + CTA), bedah *screenshot* insight (*Keep/Stop/Iterate*), dan kepatuhan *Brand IQ & Guardrails*.
2. Daftarkan `SKILL_KONTENKU_STRATEGIST` di `RemSkillRegistry.kt`.
3. Perbarui `RemPromptBuilder.kt`: tambah `FocusDomain.KONTEN`, *selective budgeting* (ringkas 1 baris saat non-konten; Brand IQ + komposisi minggu ini + maks 8 item terdekat saat relevan), serta dokumentasi singkat `[KONTEN:...]` & `[OPEN:kontenku]` di `BASE_SYSTEM_PROMPT`.
4. Perbarui `LocalArchiveSearchEngine.kt`: terima `kontenKuDao` / `kontenKuState` dan layani `scope == "konten"` dengan `IndonesianQueryExpander.buildFts4MatchQuery` + fallback `HybridSearchScorer`.

- [ ] **Step 4: Run tests to verify they pass**

Run (from `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.skills.RemSkillRegistryTest" --tests "com.ecosystemku.assistant.domain.asisten.KontenKuSearchEngineTest" --no-daemon`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/assets/skills/kontenku-strategist.md \
  android/app/src/main/java/com/ecosystemku/assistant/data/skills/RemSkillRegistry.kt \
  android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt \
  android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/LocalArchiveSearchEngine.kt \
  android/app/src/test/java/com/ecosystemku/assistant/data/skills/RemSkillRegistryTest.kt \
  android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/KontenKuSearchEngineTest.kt
git commit -m "feat(kontenku): add kontenku-strategist skill, prompt budgeting, and FTS4 search scope"
```

---

### Task 4: Protokol Tag `[KONTEN:...]`, Native Tool `manage_konten`, & `RemActionDispatcher` (termasuk Read-Only & Anti-Ambiguitas)

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallMapper.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemActionDispatcher.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/network/SseTagParserKontenTest.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/network/ToolCallMapperKontenTest.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/KontenKuActionDispatcherTest.kt`

**Interfaces:**
- Produces in `SseTagParser`: `sealed class KontenChatAction` (`AddDraft`, `EditDraft`, `SetStatus`, `Schedule`, `AddHook`, `LogLearning`, `LogReview`), `val kontenActions: List<KontenChatAction>` di `ParsedFinal`, serta dukung `"kontenku"` pada `[OPEN:kontenku]`.
- Produces in `RemToolDefinitions`: tool `"manage_konten"` di `ALL_TOOLS` (tetap TIDAK masuk `READ_ONLY_TOOLS`) dan `"konten"` di `search_archive` scope.
- Produces in `RemActionDispatcher`: pemrosesan `parsed.kontenActions` dengan `TargetResolution` anti-ambiguitas.

- [ ] **Step 1: Write failing tests for tag parsing, tool mapping, ambiguous target resolution, and read-only temporary blocking**

1. `SseTagParserKontenTest.kt`: uji `[KONTEN:ADD_DRAFT|...]`, `[KONTEN:SET_STATUS|...]`, `[KONTEN:SCHEDULE|...]`, `[KONTEN:ADD_HOOK|...]`, `[KONTEN:LOG_LEARNING|...]`, `[OPEN:kontenku]`, dan memastikan tag terhapus bersih dari teks tampilan.
2. `ToolCallMapperKontenTest.kt`: uji mapping `manage_konten` ke `MappedToolCalls.kontenActions` dan pastikan `READ_ONLY_TOOLS` tetap hanya `search_archive` & `read_url`.
3. `KontenKuActionDispatcherTest.kt`: uji `TargetResolution.Ambiguous` saat 2 item punya judul mirip (`"Tips Gaji A"` & `"Tips Gaji B"`), serta pastikan helper deteksi mutasi `RemChatOrchestrator` menandai `kontenActions` sebagai write action yang diblokir saat `isReadOnlyTemporary == true`.

- [ ] **Step 2: Run tests to verify they fail**

Run (from `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.SseTagParserKontenTest" --tests "com.ecosystemku.assistant.data.network.ToolCallMapperKontenTest" --tests "com.ecosystemku.assistant.domain.asisten.KontenKuActionDispatcherTest" --no-daemon`
Expected: FAIL

- [ ] **Step 3: Implement `[KONTEN:...]`, `manage_konten`, `ToolCallMapper`, `RemActionDispatcher`, & temporary guard in `RemChatOrchestrator`**

Implementasi penuh parser, mapper, dispatcher anti-ambiguitas, dan guard `isReadOnlyTemporary` (bila ada `kontenActions` saat mode temporary, jangan memanggil dispatcher mutasi).

- [ ] **Step 4: Run tests to verify they pass**

Run (from `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.SseTagParserKontenTest" --tests "com.ecosystemku.assistant.data.network.ToolCallMapperKontenTest" --tests "com.ecosystemku.assistant.domain.asisten.KontenKuActionDispatcherTest" --no-daemon`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt \
  android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt \
  android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallMapper.kt \
  android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemActionDispatcher.kt \
  android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt \
  android/app/src/test/java/com/ecosystemku/assistant/data/network/SseTagParserKontenTest.kt \
  android/app/src/test/java/com/ecosystemku/assistant/data/network/ToolCallMapperKontenTest.kt \
  android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/KontenKuActionDispatcherTest.kt
git commit -m "feat(kontenku): add manage_konten tool, KONTEN chat tags, and action dispatcher"
```

---

### Task 5: `KontenKuAiClient` (3 Variasi Pembuka, Repurpose, AI Schedule Planner, Saran Pilar)

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/network/KontenKuAiClient.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/network/KontenKuAiClientTest.kt`

**Interfaces:**
- Consumes: `DirectLlmClient`, `ApiKeyStore`, `ContentProfileEntity`, `ContentItemEntity`, `KontenKuHelpers`
- Produces in `KontenKuAiClient`:
  - `data class HookVariationOption(val pattern: String, val hookText: String, val angleNote: String)`
  - `data class RepurposeDraftResult(val platform: String, val format: String, val title: String, val hook: String, val body: String, val cta: String)`
  - `data class PlannedScheduleSuggestion(val itemId: Long, val scheduledDate: String, val reason: String)`
  - `suspend fun generateHookVariations(item: ContentItemEntity, profile: ContentProfileEntity): Result<List<HookVariationOption>>`
  - `suspend fun repurposeContent(item: ContentItemEntity, targetPlatform: String, targetFormat: String, profile: ContentProfileEntity): Result<RepurposeDraftResult>`
  - `suspend fun planWeeklySchedule(unscheduled: List<ContentItemEntity>, weekStartDate: String, profile: ContentProfileEntity): Result<List<PlannedScheduleSuggestion>>`
  - `suspend fun suggestPillars(nicheHint: String, profile: ContentProfileEntity): Result<List<String>>`
  - Pure JSON parsing helpers (`parseHookVariationsJson`, `parseRepurposeJson`, `parseSchedulePlanJson`, `parsePillarsJson`) yang tahan terhadap wrapper markdown ```` ```json ... ``` ````.

- [ ] **Step 1: Write failing unit tests for JSON parsers (including fenced markdown fallback & malformed payloads)**

Di `KontenKuAiClientTest.kt`, uji parsing 4 tipe output (termasuk respons yang terbungkus ```` ```json ```` dan item schedule dengan `itemId` yang tidak valid disaring keluar).

- [ ] **Step 2: Run test to verify it fails**

Run (from `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.KontenKuAiClientTest" --no-daemon`
Expected: FAIL

- [ ] **Step 3: Implement `KontenKuAiClient.kt`**

Gunakan pola `DirectLlmClient` + `ApiKeyStore` (mirip `IdekuAiClient.kt`), injeksikan `brandTone`, `audienceSummary`, `guardrails`, dan `pillars` ke prompt, dan pakai parser JSON strict dengan pembersihan markdown.

- [ ] **Step 4: Run test to verify it passes**

Run (from `android/`): `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.KontenKuAiClientTest" --no-daemon`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/network/KontenKuAiClient.kt \
  android/app/src/test/java/com/ecosystemku/assistant/data/network/KontenKuAiClientTest.kt
git commit -m "feat(kontenku): add KontenKuAiClient for hooks, repurposing, schedule planning, and pillars"
```

---

### Task 6: UI Jetpack Compose (`KontenKuScreen`, `KontenKuModals`), `AppsHubScreen`, Handoff, Lintas Modul, & Dokumentasi

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/theme/Color.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kontenku/KontenKuScreen.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kontenku/KontenKuModals.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/AppsHubScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/ideku/IdekuScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/linkku/LinkkuScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`
- Modify: `README.md`

**Interfaces:**
- Consumes: `KontenKuUiState`, `KontenKuActions`, `KontenKuAiClient`, `DailyOsDao`, `IdekuScreen`, `LinkkuScreen`
- Produces in `AsistenViewModel`:
  - `val kontenKuState: StateFlow<KontenKuUiState>` (atau bagian dari `AsistenUiState`)
  - `fun createKontenKuActions(): KontenKuActions`
  - `fun startKontenHandoffSession(item: ContentItemEntity, evaluateMode: Boolean = false)` — membuat sesi obrolan baru ber-judul konteks item, menyetel `activeSkillIdsJson` ke `[SKILL_KONTENKU_STRATEGIST]`, dan memicu pesan pembuka konteks ringan.
  - `suspend fun syncKontenScheduleToDailyOs(item: ContentItemEntity)` — membuat/memperbarui to-do di `DailyOsDao` dan menyimpan `dailyOsTodoId`.
- Produces in `MainActivity`: state `showKontenKu`, handling `[OPEN:kontenku]`, dan callback handoff yang menutup `showKontenKu` serta mengarahkan `selectedTab = AppTab.ASISTEN`.

- [ ] **Step 1: Add `AppKontenKu` accent color to `Color.kt` and `KontenKuActions` wiring in `AsistenViewModel.kt`**

Tambahkan `AppKontenKu` di `Color.kt`, lalu siapkan `kontenKuDao`, `kontenKuAiClient`, `kontenKuState`, `createKontenKuActions()`, `startKontenHandoffSession(...)`, `syncKontenScheduleToDailyOs(...)`, serta `promoteIdekuToKontenKu(...)` dan `saveLinkkuToHookBank(...)` di `AsistenViewModel.kt`.

- [ ] **Step 2: Build `KontenKuScreen.kt` and `KontenKuModals.kt` (3 Tabs: `Dapur Konten`, `Jadwal`, `Profil & Catatan`)**

Implementasikan:
1. Tab `Dapur Konten` (4 status pipeline, filter, kartu item dengan label tujuan ramah pengguna, tombol *3 Variasi Pembuka*, *Ubah Format*, *Poles Bareng Rem*, dan sheet editor lengkap).
2. Tab `Jadwal` (kalender Senin–Minggu, bar keseimbangan 3 tujuan & pilar, tombol *Bantu Atur Jadwal* dengan sheet preview checklist, tombol *Kirim ke Daily OS*).
3. Tab `Profil & Catatan` (*Brand IQ*, *CTA Library*, *Bank Hook* + tombol *Rekam Ide Suara*, daftar *Catatan Hasil* + tombol *"Evaluasi di Chat Rem"* pada kartu `PUBLISHED`).

- [ ] **Step 3: Wire `AppsHubScreen.kt`, `MainActivity.kt`, `IdekuScreen.kt`, `LinkkuScreen.kt`, and update `README.md`**

Tambahkan kartu modul **KontenKu** di `AppsHubScreen.kt`, overlay + handoff di `MainActivity.kt`, tombol opsional *"Jadikan Konten"* di `IdekuScreen.kt` dan *"Simpan ke Bank Hook"* di `LinkkuScreen.kt`, serta perbarui dokumentasi skema Room v21, modul, dan skill di `README.md`.

- [ ] **Step 4: Compile Android project and run full unit test suite**

Run (from `android/`): `gradle :app:testDebugUnitTest :app:compileDebugKotlin --no-daemon`
Expected: PASS (0 compile errors, all unit tests pass).

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/theme/Color.kt \
  android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kontenku/ \
  android/app/src/main/java/com/ecosystemku/assistant/ui/apps/AppsHubScreen.kt \
  android/app/src/main/java/com/ecosystemku/assistant/ui/apps/ideku/IdekuScreen.kt \
  android/app/src/main/java/com/ecosystemku/assistant/ui/apps/linkku/LinkkuScreen.kt \
  android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt \
  android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt \
  README.md
git commit -m "feat(kontenku): add KontenKu 3-tab UI, AppsHub wiring, handoff, and docs"
```
