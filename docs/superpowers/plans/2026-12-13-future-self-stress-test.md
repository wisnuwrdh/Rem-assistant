# Future-Self Stress Test Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Membangun mesin simulasi keputusan deterministik 0-token (`FutureStressTestEngine`) beserta integrasi tool/skill di chat Rem dan BottomSheet *"Uji Dampak"* di `CuciMoney+`, `IdeKu`, dan `KontenKu`.

**Architecture:** Satu engine pure-Kotlin menghitung *baseline* 60 hari dan proyeksi dampak 30–90 hari lintas 4 modul (`CuciMoney+`, `Daily OS`/`IdeKu`, `KontenKu`, `Kronik`+`KG`) secara read-only. Jalur chat memanfaatkan pipeline read-only `LocalArchiveSearchEngine` / `RemChatOrchestrator` (`scope = "stress_test"`) dengan tool native `stress_test` dan fallback `[STRESS:...]`, sementara jalur UI modul memanggil engine langsung via `StressTestPreviewSheet` dan mendukung handoff ke chat.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Room entities (read-only), Kotlinx Serialization, JUnit4 JVM tests (`isReturnDefaultValues = true`).

**Spec:** `docs/superpowers/specs/2026-12-13-future-self-stress-test-design.md`

## Global Constraints

- **Zero DB Migration & Read-Only:** `AssistantDatabase` tetap `version = 22`; simulasi tidak boleh menulis atau memutasi data di DAO mana pun.
- **No LLM Math:** Seluruh angka proyeksi rupiah, persentase budget, pergeseran wishlist, dan verdict dihitung deterministik di `FutureStressTestEngine`.
- **Privacy Isolation:** Tautan privat `LinkKu` (`isPrivate = true`) dan vault `Hesych` tidak boleh dibaca atau masuk ke simulasi.
- **Pure-JVM Engine:** `FutureStressTestEngine` dan `FutureStressTestModels` dilarang mengimpor `android.*` atau `Context` (hanya Kotlin stdlib + `java.time.*` + entity/KG DTO).
- **Multi-Book Rule:** UI `CuciMoney+` & Wishlist `IdeKu` otomatis memakai `cuciMoneyState.currentBookId`; di Chat, jika buku > 1 dan tidak disebut pada skenario finansial, wajib tanya buku via `[CHOICES:single|...]` terlebih dahulu.
- **Documentation Sync:** Pembaruan kode harus disertai update `README.md`.

## Review Focus

1. `delayStartMonths = 2` pada `horizon = DAYS_60` menggeser jendela ke `[today + 2 bln .. +4 bln]` dengan `projectedStartBuffer = netLiquidBuffer + monthlyNet * 2` sehingga dampak pasca-belanja tetap tersimulasi penuh (Task 1).
2. Skenario finansial di chat tanpa `book` saat `books.size > 1` tidak boleh menggabungkan saldo/transaksi antar-buku; engine/tool mengembalikan instruksi klarifikasi daftar buku untuk `[CHOICES:single|...]` (Task 1 & Task 2).
3. Histori `PUBLISHED = 0` di `KontenKu` menghasilkan `KUNING` (bukan `MERAH`) untuk target `1..2/minggu`, dan `netNewSlots` (dikurangi item minggu ini yang sudah punya `dailyOsTodoId != null`) menambah `+1` todo & `+1.5f` jam/minggu ke `Kapasitas & Habit` + `Energi & Kronik` (Task 1).
4. Akun utang (`type in {"credit", "debt", "hutang"}`) mengurangi `liquidAssets`, sementara `isSavings == true` dan `includeAsset == false` dikecualikan dari `netLiquidBuffer` (Task 1).
5. Domain dengan `isImpactedByScenario == false` tidak boleh menarik `overallVerdict` menjadi `KUNING`/`MERAH` (Task 1).

---

### Task 1: Pure-Kotlin `FutureStressTestEngine` & Models

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/domain/stresstest/FutureStressTestModels.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/domain/stresstest/FutureStressTestEngine.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/domain/stresstest/FutureStressTestEngineTest.kt`

**Interfaces:**
- Consumes: Room entity models (`CuciBookEntity`, `CuciAccountEntity`, `CuciTransactionEntity`, `CuciMasterBudgetEntity`, `CuciWishlistEntity`, `DailyOsHabitEntity`, `DailyOsTodoEntity`, `IdekuIdeaEntity`, `ContentItemEntity`, `KronikEntryEntity`), `KgTripleSummary`, `DailyOsHelpers`, `CuciMoneyHelpers`, `KontenKuHelpers`.
- Produces:
  - `StressHorizon`, `StressVerdict`, `StressTestSnapshot`, `StressTestScenario`, `DomainImpact`, `StressTestReport`
  - `FutureStressTestEngine.evaluate(snapshot: StressTestSnapshot, scenario: StressTestScenario): StressTestReport`
  - `FutureStressTestEngine.formatForLlm(report: StressTestReport): String`
  - `FutureStressTestEngine.parseScenarioQuery(rawQuery: String): StressTestScenario`
  - `FutureStressTestEngine.requiresBookClarification(snapshot: StressTestSnapshot, scenario: StressTestScenario): List<String>`

- [ ] **Step 1: Tulis unit test awal `FutureStressTestEngineTest` untuk 5 skenario inti (Review Focus 1–5)**
  Verifikasi:
  - `evaluate_oneTimePurchase_computesNetBufferWithDebtAndExcludesSavingsAndIncludeAssetFalse`
  - `evaluate_delayStartMonths_shiftsWindowAndImprovesAffordability`
  - `evaluate_uninvolvedDomain_doesNotPolluteOverallVerdict`
  - `evaluate_kontenZeroHistory_returnsKuningForLowTargetAndCouplesNetNewTodos`
  - `requiresBookClarification_returnsBookNames_whenFinancialScenarioOmitsBookAcrossMultipleBooks`
  - `evaluate_sparseDataUnder14Days_setsConfidenceNote`

- [ ] **Step 2: Jalankan test untuk memastikan gagal sebelum implementasi**
  Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.domain.stresstest.FutureStressTestEngineTest" --no-daemon`
  Expected: FAIL (`Unresolved reference: FutureStressTestEngine`).

- [ ] **Step 3: Buat `FutureStressTestModels.kt` & `FutureStressTestEngine.kt`**
  Implementasi pure Kotlin sesuai §5.2, §6.1, §6.2, dan §8 di spec:
  - Hitung baseline 60 hari (`[today - 59d .. today]`), pisahkan aset likuid vs utang (`credit`/`debt`/`hutang`), `isSavings == false`, `includeAsset == true`, transfer non-pair.
  - Hitung `baseSavingsRate` dan penundaan wishlist aktif non-`Selesai` (mengecualikan `excludeWishlistTitleOrId`).
  - Coupling `KontenKu`: `netNewSlots = (targetWeeklyContent - syncedThisWeek).coerceAtLeast(0)` menambah `+1` todo dan `+1.5f` jam/minggu ke `effectiveWeeklyTodos`/`effectiveWeeklyHours` bila `addedWeekly*` lebih kecil.
  - Bangkitkan `dominoEffects`, `alternativesSuggested` (cicil 6 bln & tunda 2 bln untuk finansial kuning/merah; parkir 1 proyek / turun 1 slot konten untuk kapasitas/konten kuning/merah), dan `formatForLlm(report)` yang ringkas (< 1.800 karakter).

- [ ] **Step 4: Jalankan unit test `FutureStressTestEngineTest` dan pastikan lulus**
  Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.domain.stresstest.FutureStressTestEngineTest" --no-daemon`
  Expected: PASS (semua test hijau).

- [ ] **Step 5: Commit Task 1**
  ```bash
  git add android/app/src/main/java/com/ecosystemku/assistant/domain/stresstest/ android/app/src/test/java/com/ecosystemku/assistant/domain/stresstest/
  git commit -m "feat(stresstest): add pure-Kotlin FutureStressTestEngine and unit tests"
  ```

---

### Task 2: Integrasi Chat Tool (`stress_test`), Tag `[STRESS:...]`, & Skill `future-stress-test`

**Files:**
- Create: `android/app/src/main/assets/skills/future-stress-test/SKILL.md`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallMapper.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/LocalArchiveSearchEngine.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/skills/RemSkillRegistry.kt`
- Modify: `android/app/src/main/assets/skills/cucimoney-financial-advisor/SKILL.md` (atau `SKILL.md` path aktual di `assets/skills/` — pastikan frasa what-if diarahkan ke `future-stress-test`)
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/network/StressTestToolMappingTest.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/skills/RemSkillRegistryTest.kt`

**Interfaces:**
- Consumes: `FutureStressTestEngine` (Task 1).
- Produces:
  - Tool native `stress_test` di `RemToolDefinitions.ALL_TOOLS` + `TEMPORARY_TOOLS` + `READ_ONLY_TOOLS`
  - Tag `[STRESS:...]` di `SseTagParser` dipetakan menjadi `SearchQueryAction(scope = "stress_test", query = ...)` agar langsung berjalan lewat putaran read-only `RemChatOrchestrator` & `LocalArchiveSearchEngine.searchWithMeta`
  - Built-in skill `RemSkillSelector.SKILL_STRESS_TEST = "future-stress-test"` dengan prioritas di atas `SKILL_FINANCIAL_ADVISOR` untuk frasa simulasi/kelayakan (`"mampu beli"`, `"worth it"`, `"cicil vs tunai"`, `"tunda beli"`, `"stress test"`, `"uji dampak"`).

- [ ] **Step 1: Tulis unit test `StressTestToolMappingTest` & tambah test routing di `RemSkillRegistryTest`**
  Verifikasi:
  - `SseTagParser.parseFinal` mengurai `[STRESS:title=Laptop;book=Personal;spend=12000000;horizon=60]` menjadi `searchActions` dengan `scope == "stress_test"` dan membersihkan teks tag dari `cleanText`.
  - `ToolCallMapper.mapToolCalls` memetakan fungsi `stress_test` menjadi `SearchQueryAction(scope = "stress_test", query = ...)` yang round-trip sempurna lewat `FutureStressTestEngine.parseScenarioQuery`.
  - `RemSkillSelector` memprioritaskan `future-stress-test` pada query `"mampu beli laptop 12jt gak?"` tanpa bentrok.

- [ ] **Step 2: Jalankan test untuk memastikan gagal**
  Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.StressTestToolMappingTest" --tests "com.ecosystemku.assistant.data.skills.RemSkillRegistryTest" --no-daemon`
  Expected: FAIL.

- [ ] **Step 3: Implementasi tool, tag parser, skill, & eksekusi di `LocalArchiveSearchEngine` + `RemChatOrchestrator`**
  - Tambah `STRESS` ke `ACTION_TAG_BODY`, `TRAILING_UNCLOSED_SYSTEM_TAG_REGEX`, dan `parseStressPayload` di `SseTagParser`.
  - Tambah `tool("stress_test", ...)` di `RemToolDefinitions` (`ALL_TOOLS`, `TEMPORARY_TOOLS`, `READ_ONLY_TOOLS`) dan `mapStressTest(args)` di `ToolCallMapper`.
  - Di `LocalArchiveSearchEngine.searchWithMeta`: tangani `scope == "stress_test"` — cek `requiresBookClarification` terlebih dahulu (jika perlu buku, kembalikan instruksi tanya buku dengan daftar nama buku untuk `[CHOICES:single|...]`); jika siap, panggil `FutureStressTestEngine.evaluate` dengan snapshot data (`cuciMoneyState`, `dailyOsState`, `idekuState`, `kontenKuState`, `kronikDao.getVisibleEntries(200)`, `kgRepository` active triples) dan kembalikan `FutureStressTestEngine.formatForLlm(report)` + `ChatContextTraceItem(kind = "stress_test", ...)`.
  - Di `RemChatOrchestrator`: tambahkan label status `"Menjalankan simulasi dampak..."` untuk `scope == "stress_test"`.
  - Buat `assets/skills/future-stress-test/SKILL.md` dan daftarkan di `RemSkillSelector`.

- [ ] **Step 4: Jalankan test parser, mapper, dan skill registry**
  Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.StressTestToolMappingTest" --tests "com.ecosystemku.assistant.data.skills.RemSkillRegistryTest" --tests "com.ecosystemku.assistant.data.network.SseTagParserTest" --tests "com.ecosystemku.assistant.data.network.ToolCallMapperTest" --no-daemon`
  Expected: PASS.

- [ ] **Step 5: Commit Task 2**
  ```bash
  git add android/app/src/main/assets/skills/ android/app/src/main/java/com/ecosystemku/assistant/ android/app/src/test/java/com/ecosystemku/assistant/
  git commit -m "feat(stresstest): wire stress_test tool, [STRESS] fallback tag, and built-in skill"
  ```

---

### Task 3: BottomSheet 0-Token `StressTestPreviewSheet` & Integrasi 3 Modul + Handoff Chat

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/components/StressTestPreviewSheet.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyScreen.kt` (dan/atau sheet tabungan terkait)
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/ideku/IdekuScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/kontenku/KontenKuScreen.kt`

**Interfaces:**
- Consumes: `FutureStressTestEngine` (Task 1), `RemSkillSelector.SKILL_STRESS_TEST` (Task 2).
- Produces:
  - `AsistenViewModel.buildStressTestSnapshot(bookIdOverride: Long? = null): StressTestSnapshot` (suspend/memoized snapshot dari state + Kronik/KG)
  - `AsistenViewModel.startStressTestHandoffSession(report: StressTestReport, scenario: StressTestScenario): Boolean` (meniru `startKontenHandoffSession`: buat sesi baru berjudul `"Stress Test: ..."`, aktifkan skill `future-stress-test`, kirim ringkasan laporan lokal ke Rem untuk dibedah)
  - `@Composable fun StressTestPreviewSheet(initialScenario: StressTestScenario, snapshotProvider: suspend () -> StressTestSnapshot, mode: StressPreviewMode, onDiscussWithRem: (StressTestReport, StressTestScenario) -> Unit, onDismiss: () -> Unit)`

- [ ] **Step 1: Tambahkan `buildStressTestSnapshot` dan `startStressTestHandoffSession` di `AsistenViewModel`**
  Pastikan tidak mutasi state/DB selain membuat sesi chat saat user menekan *"Diskusikan di Chat Rem"*.

- [ ] **Step 2: Buat `StressTestPreviewSheet.kt` (0-token interaktif)**
  - Mendukung 3 mode kontrol ringkas tanpa LLM:
    - `WISHLIST`: chip *Beli Tunai*, *Cicil 6 Bln*, *Tunda 2 Bln*.
    - `IDEA_PROJECT`: chip *Ringan +3j/mgg*, *Sedang +7j/mgg*, *Berat +12j/mgg*.
    - `KONTEN_TARGET`: stepper target `1..7` konten/minggu.
  - Menampilkan badge verdict (`AMAN` / `KUNING` / `MERAH`), `confidenceNote`, `domainImpacts` yang terdampak, `dominoEffects`, dan tombol *"Diskusikan di Chat Rem"*.

- [ ] **Step 3: Pasang tombol pemicu di `CuciMoneyScreen`, `IdekuScreen`, `KontenKuScreen`, dan sambungkan callback handoff di `MainActivity`**
  - `CuciMoneyScreen` (Wishlist tab/detail) & `IdekuScreen` (Wishlist detail): tombol *"Uji Dampak Beli"* (`currentBookId`, `excludeWishlistTitleOrId`).
  - `IdekuScreen` (Idea `Belum`/`Parkir` detail): tombol *"Uji Kapasitas"*.
  - `KontenKuScreen` (Tab `Jadwal`): tombol *"Uji Target"*.
  - `MainActivity`: menutup overlay modul aktif dan pindah ke `AppTab.ASISTEN` saat *"Diskusikan di Chat Rem"* ditekan.

- [ ] **Step 4: Verifikasi kompilasi APK Debug**
  Run: `gradle :app:assembleDebug --no-daemon`
  Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Commit Task 3**
  ```bash
  git add android/app/src/main/java/com/ecosystemku/assistant/
  git commit -m "feat(stresstest): add 0-token StressTestPreviewSheet and module handoff entry points"
  ```

---

### Task 4: Full Verification & Sinkronisasi `README.md`

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Perbarui `README.md`**
  Dokumentasikan tool `stress_test` / tag `[STRESS:...]`, built-in skill `future-stress-test` (total skill bawaan menjadi 8), paket `domain/stresstest/`, serta tombol *"Uji Dampak"* / *"Uji Kapasitas"* / *"Uji Target"* di CuciMoney+, IdeKu, dan KontenKu.

- [ ] **Step 2: Jalankan seluruh JVM unit tests & build Debug APK**
  Run: `gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon --stacktrace`
  Expected: Seluruh unit test PASS tanpa error dan APK berhasil dibuild.

- [ ] **Step 3: Commit Task 4**
  ```bash
  git add README.md
  git commit -m "docs: document Future-Self Stress Test engine, tool, skill, and UI entry points"
  ```
