# Jadwal Otomatis Panggung Rem (4 Slot) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Menambahkan jadwal otomatis 4 slot (`Pagi`, `Siang`, `Sore`, `Malam`) dengan toggle terpisah untuk mengganti wallpaper dan kostum Live2D (termasuk kostum kustom hasil impor ZIP dari `CostumeStore`) saat aplikasi aktif.

**Architecture:** Konfigurasi jadwal disimpan sebagai JSON di `SharedPreferences` (`asisten_prefs`) tanpa migrasi Room DB. Logika resolusi slot aktif, wrap-around tengah malam, override manual, fallback kostum terhapus, dan pembersihan file wallpaper aman dipisah ke helper murni Kotlin di `live2d/` agar dapat di-unit-test JVM. `AsistenViewModel` mengevaluasi jadwal saat `ON_START`, masuk tab Asisten, saat jadwal diubah, saat bicara/Mode Telepon selesai, serta melalui ticker coroutine 60 detik hanya saat foreground dan minimal satu toggle aktif. UI ditempatkan di komponen baru `SetelanStageScheduleSection.kt` di dalam kartu **Tampilan** pada `SetelanScreen.kt`.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), `kotlinx.serialization`, `SharedPreferences`, `WebViewAssetLoader`, JUnit 4 (JVM unit tests).

**Spec:** [2026-12-20-stage-schedule-design.md](file:///data/user/0/com.agy/files/Rem-assistant/docs/superpowers/specs/2026-12-20-stage-schedule-design.md)

## Global Constraints

- `AssistantDatabase` tetap di `version = 22` (tanpa migrasi DB, tanpa dependency baru, tanpa `AlarmManager` / `WorkManager`).
- Default 4 slot tetap: `Pagi` (`05:00`), `Siang` (`11:00`), `Sore` (`15:00`), `Malam` (`18:30`); jam dapat diedit lewat `RemTimePickerDialog` (`ui/components/RemPickers.kt`).
- Toggle `Ganti Wallpaper Otomatis` dan `Ganti Kostum Otomatis` independen.
- Daftar kostum bersumber langsung dari `availableCostumes` (`CostumeStore.listCostumeOptions()`), dan kostum kustom wajib dimuat melalui `CostumeOption.versionedModelUrl()`.
- Nilai `Redupkan Background` (`dimAlpha`) tetap global (`asisten_wallpaper_dim`).
- Wallpaper jadwal belum termasuk Backup ZIP v3 / Google Drive Cloud Backup pada tahap ini.
- Ikuti aturan sinkronisasi dokumentasi repo: perbarui ringkasan di `README.md` saat kode selesai.

## Review Focus

1. **Wrap-around tengah malam (`23:59 → 00:05`) dengan override manual:** Jika user override kostum pada `23:30` (siklus `NIGHT` hari D), pada `00:05` hari D+1 `cycleKey` harus tetap `D|night` sehingga pilihan manual tidak langsung tertimpa balik.
2. **Urutan jam kustom tidak menaik (mis. user set `MORNING` ke `20:00` dan `NIGHT` ke `06:00`):** Resolver harus selalu mengurutkan berdasarkan `startMinuteOfDay`, bukan urutan enum.
3. **JSON jadwal rusak / versi tidak lengkap di `asisten_prefs`:** `StageScheduleCodec.decode` harus mengembalikan default 4 slot yang valid tanpa melempar exception.
4. **Kostum impor yang dijadwalkan dihapus atau hilang setelah restore:** Slot harus dibersihkan lewat `sanitizeDeletedCostume` atau otomatis fallback ke manual valid / `"maid"` tanpa blank screen.
5. **Menghapus atau mengganti wallpaper manual/satu slot:** Pembersihan folder `stage_wallpaper/` tidak boleh menghapus file yang masih dipakai slot lain atau `asisten_wallpaper_file`.

---

### Task 1: Model Jadwal, Codec JSON, & Pure Resolver (TDD)

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/live2d/StageScheduleModels.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/live2d/StageScheduleResolver.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/live2d/StageScheduleResolverTest.kt`

**Interfaces:**
- Consumes: `CostumePrefsKeys.COSTUME_MAID_ID` dari `live2d/CostumeModels.kt`.
- Produces:
  - `StageSchedulePrefsKeys` (`PREF_SCHEDULE_JSON`, `PREF_WP_LAST_KEY`, `PREF_COSTUME_LAST_KEY`).
  - `enum class StageTimeSlot(val id: String, val label: String, val defaultHour: Int, val defaultMinute: Int)` dengan `MORNING("morning", "Pagi", 5, 0)`, `NOON("noon", "Siang", 11, 0)`, `AFTERNOON("afternoon", "Sore", 15, 0)`, `NIGHT("night", "Malam", 18, 30)`.
  - `@Serializable data class StageScheduleSlotConfig(val slotId: String, val startMinuteOfDay: Int, val wallpaperFile: String? = null, val costumeId: String? = null)`.
  - `@Serializable data class StageScheduleConfig(val wallpaperScheduleEnabled: Boolean = false, val costumeScheduleEnabled: Boolean = false, val slots: List<StageScheduleSlotConfig> = defaultSlots())`.
  - `data class ResolvedSlotOccurrence(val slot: StageScheduleSlotConfig, val slotEnum: StageTimeSlot, val cycleDate: LocalDate, val cycleKey: String)`.
  - `object StageScheduleCodec`: `fun decode(rawJson: String?): StageScheduleConfig`, `fun encode(config: StageScheduleConfig): String`, `fun normalize(config: StageScheduleConfig): StageScheduleConfig`.
  - `object StageScheduleResolver`:
    - `fun resolveActiveSlotOccurrence(nowDate: LocalDate, nowMinuteOfDay: Int, config: StageScheduleConfig): ResolvedSlotOccurrence`
    - `fun resolveEffectiveWallpaperFile(slotWallpaper: String?, manualWallpaper: String?, existingFiles: Set<String>): String?`
    - `fun resolveEffectiveCostumeId(slotCostumeId: String?, manualCostumeId: String, availableIds: Set<String>): String`
    - `fun shouldApplyScheduledChange(enabled: Boolean, cycleKey: String, lastAppliedKey: String?): Boolean`
    - `fun sanitizeDeletedCostume(config: StageScheduleConfig, deletedCostumeId: String): StageScheduleConfig`
    - `fun referencedWallpaperFiles(config: StageScheduleConfig, manualWallpaperFile: String?): Set<String>`
    - `fun formatMinuteOfDay(minuteOfDay: Int): String`
    - `fun parseMinuteOfDay(hhMm: String, fallbackMinuteOfDay: Int): Int`

- [ ] **Step 1: Tulis failing unit test di `StageScheduleResolverTest.kt`**

Buat test JUnit 4 untuk mengunci seluruh aturan spec dan **Review Focus**:
- `defaultConfig_hasFourOrderedSlotsWithSpecTimes()`: memastikan 4 slot (`05:00`, `11:00`, `15:00`, `18:30`) dan kedua toggle `false`.
- `resolveActiveSlotOccurrence_handlesRegularBoundaries()`: cek `05:00 -> morning`, `10:59 -> morning`, `11:00 -> noon`, `14:59 -> noon`, `15:00 -> afternoon`, `18:29 -> afternoon`, `18:30 -> night`, `23:59 -> night`.
- `resolveActiveSlotOccurrence_wrapsAroundMidnightUsingPreviousCycleDate()`: `LocalDate.of(2026, 12, 20)` pukul `02:00` menghasilkan `slotEnum == StageTimeSlot.NIGHT`, `cycleDate == LocalDate.of(2026, 12, 19)`, dan `cycleKey == "2026-12-19|night"`; sama dengan `2026-12-19` pukul `23:30`.
- `resolveActiveSlotOccurrence_sortsUnsortedCustomSlotTimes()`: saat `morning` diatur ke `20:00` dan `night` ke `06:00`, pukul `07:00` memilih `night` dan pukul `20:30` memilih `morning`.
- `resolveActiveSlotOccurrence_handlesDuplicateStartTimesDeterministically()`: dua slot dengan jam sama `12:00` tidak crash dan selalu memilih slot yang sama pada pemanggilan berulang.
- `codecDecode_fallsBackOnCorruptOrPartialJson()`: string kosong, JSON rusak `"{bad"`, dan JSON yang hanya berisi 1 slot tetap menghasilkan 4 slot ter-normalisasi dengan `startMinuteOfDay` di-coerce ke `0..1439`.
- `shouldApplyScheduledChange_respectsEnabledAndLastAppliedKey()`: `enabled=false -> false`; `cycleKey == lastAppliedKey -> false`; `cycleKey != lastAppliedKey -> true`.
- `sanitizeDeletedCostume_clearsMatchingIdOnly()`: hanya slot yang menunjuk `deletedId` yang berubah ke `null`, slot lain dan toggle tetap utuh.
- `resolveEffectiveCostumeId_fallsBackToManualThenMaid()`: slot valid -> slot; slot terhapus -> manual valid; slot & manual terhapus -> `"maid"`.
- `resolveEffectiveWallpaperFile_fallsBackWhenFileMissing()`: slot file ada -> slot; slot null/hilang -> manual jika ada; keduanya hilang -> `null`.
- `referencedWallpaperFiles_includesManualAndAllNonBlankSlotFiles()`: mengembalikan himpunan gabungan manual + semua slot tanpa duplikat/blank.
- `formatAndParseMinuteOfDay_roundTrips()`: `formatMinuteOfDay(5 * 60) == "05:00"`, `parseMinuteOfDay("18:30", 0) == 1110`, string invalid mengembalikan `fallbackMinuteOfDay`.

- [ ] **Step 2: Jalankan test untuk memastikan gagal**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.live2d.StageScheduleResolverTest"` (dari `android/`)
Expected: FAIL (kelas `StageScheduleModels` / `StageScheduleResolver` belum ada). *(Catatan: bila lingkungan lokal belum punya binary `gradle`, verifikasi melalui CI / Android Studio.)*

- [ ] **Step 3: Implementasikan `StageScheduleModels.kt` dan `StageScheduleResolver.kt`**

- Di `StageScheduleModels.kt`, definisikan `StageSchedulePrefsKeys`, `StageTimeSlot`, `StageScheduleSlotConfig`, `StageScheduleConfig`, `ResolvedSlotOccurrence`, dan `StageScheduleCodec` (memakai `Json { ignoreUnknownKeys = true; encodeDefaults = true }` dan `normalize` yang memastikan tepat 4 slot unik berurutan sesuai `StageTimeSlot.entries`, `startMinuteOfDay.coerceIn(0, 1439)`, serta trim/nullify string blank).
- Di `StageScheduleResolver.kt`, implementasikan seluruh fungsi pure Kotlin sesuai blok **Interfaces**. Untuk tie-break jam duplikat, gunakan `compareBy({ it.startMinuteOfDay }, { StageTimeSlot.fromId(it.slotId)?.ordinal ?: Int.MAX_VALUE })` dan `lastOrNull { it.startMinuteOfDay <= clampedMinute }`.

- [ ] **Step 4: Jalankan test dan pastikan lulus**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.live2d.StageScheduleResolverTest"` (dari `android/`)
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/live2d/StageScheduleModels.kt android/app/src/main/java/com/ecosystemku/assistant/live2d/StageScheduleResolver.kt android/app/src/test/java/com/ecosystemku/assistant/live2d/StageScheduleResolverTest.kt
git commit -m "feat(live2d): add 4-slot stage schedule models, codec, and pure resolver"
```

---

### Task 2: Penyimpanan Wallpaper Aman Multi-Slot & Integrasi `AsistenViewModel`

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/live2d/StageWallpaperStorage.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/live2d/StageWallpaperStorageTest.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt` (sekitar lines 195–290, 611–740, 863–875, 1668–1900, 3549–3655)

**Interfaces:**
- Consumes: `StageSchedulePrefsKeys`, `StageScheduleConfig`, `StageScheduleCodec`, `StageScheduleResolver`, `StageTimeSlot` dari Task 1; `CostumeOption.versionedModelUrl()` dari `CostumeModels.kt`.
- Produces:
  - `StageWallpaperStorage.cleanupUnusedFiles(dir: File, keepFileNames: Set<String>): Int` (menghapus hanya file reguler di `dir` yang namanya tidak ada di `keepFileNames`; tidak crash bila `dir` belum ada).
  - `StageWallpaperStorage.listExistingFileNames(dir: File): Set<String>`.
  - Field baru di `AsistenUiState`:
    - `val stageSchedule: StageScheduleConfig = StageScheduleConfig()`
    - `val activeScheduleSlotId: String? = null`
  - Method publik baru di `AsistenViewModel`:
    - `fun setWallpaperScheduleEnabled(enabled: Boolean)`
    - `fun setCostumeScheduleEnabled(enabled: Boolean)`
    - `fun setStageScheduleSlotTime(slotId: String, hour: Int, minute: Int)`
    - `fun setStageScheduleSlotWallpaper(slotId: String, uri: Uri)`
    - `fun clearStageScheduleSlotWallpaper(slotId: String)`
    - `fun setStageScheduleSlotCostume(slotId: String, costumeId: String?)`

- [ ] **Step 1: Tulis failing unit test di `StageWallpaperStorageTest.kt`**

Memakai `@get:Rule val tempFolder = TemporaryFolder()`:
- `cleanupUnusedFiles_deletesOnlyUnreferencedFiles()`: buat `manual.jpg`, `slot_morning.jpg`, `slot_night.jpg`, `orphan.jpg`; panggil `cleanupUnusedFiles(dir, setOf("manual.jpg", "slot_morning.jpg", "slot_night.jpg"))`; assert `orphan.jpg` terhapus (`!exists()`), tiga file lainnya tetap ada, return `1`.
- `cleanupUnusedFiles_handlesMissingDirectorySafely()`: memanggil pada directory yang belum dibuat mengembalikan `0` tanpa exception.
- `listExistingFileNames_returnsOnlyRegularFileNames()`: mengabaikan subdirektori dan mengembalikan nama file reguler saja.

- [ ] **Step 2: Jalankan test untuk memastikan gagal**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.live2d.StageWallpaperStorageTest"` (dari `android/`)
Expected: FAIL (`StageWallpaperStorage` belum ada).

- [ ] **Step 3: Implementasikan `StageWallpaperStorage.kt`**

Implementasikan `cleanupUnusedFiles(dir: File, keepFileNames: Set<String>): Int` dan `listExistingFileNames(dir: File): Set<String>` menggunakan `dir.listFiles()`.

- [ ] **Step 4: Jalankan test `StageWallpaperStorageTest` hingga lulus**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.live2d.StageWallpaperStorageTest"` (dari `android/`)
Expected: PASS.

- [ ] **Step 5: Integrasikan jadwal & multi-slot wallpaper di `AsistenViewModel.kt`**

Perubahan terarah:
1. Tambah field `stageSchedule` dan `activeScheduleSlotId` di `AsistenUiState`, serta field internal `private var stageScheduleTickerJob: Job? = null` dan `private var pendingScheduledCostumeSlotKey: String? = null`.
2. Di `decodeAndSaveWallpaperFile(app: Application, uri: Uri, filePrefix: String = "manual"): String?`:
   - Simpan file sebagai `"${filePrefix}_${System.currentTimeMillis()}.jpg"`.
   - **Hapus** blok `dir.listFiles()?.forEach { existing -> if (existing.name != newName) existing.delete() }` (line 1894–1896) agar file slot lain tidak ikut terhapus.
3. Di `setStageWallpaper` dan `clearStageWallpaper`:
   - Jangan lagi menghapus semua file folder (`listFiles()?.forEach { it.delete() }`); panggil `StageWallpaperStorage.cleanupUnusedFiles(wallpaperDir, StageScheduleResolver.referencedWallpaperFiles(schedule, nextManualFile))`.
   - Bila `schedule.wallpaperScheduleEnabled`, tulis `PREF_WP_LAST_KEY = currentCycleKey` agar pilihan manual bertahan sampai slot berikutnya.
4. Di `setRemCostume` dan branch sukses `importCostumeZip`:
   - Bila `schedule.costumeScheduleEnabled`, tulis `PREF_COSTUME_LAST_KEY = currentCycleKey` agar kostum manual/baru diimpor bertahan sampai slot berikutnya; bersihkan `pendingScheduledCostumeSlotKey`.
5. Di `deleteCostume(id)`:
   - Panggil `StageScheduleResolver.sanitizeDeletedCostume(currentSchedule, id)`, simpan JSON bila berubah, update `_uiState.stageSchedule`, dan panggil `evaluateStageSchedule()` bila jadwal kostum aktif.
6. Tambah helper internal:
   - `private fun loadStageSchedule(): StageScheduleConfig` (membaca & menormalisasi dari `PREF_SCHEDULE_JSON`).
   - `private fun saveStageSchedule(config: StageScheduleConfig)` (simpan JSON, update `_uiState`, dan sinkronkan ticker `syncStageScheduleTicker()`).
   - `private fun currentCycleOccurrence(schedule: StageScheduleConfig): ResolvedSlotOccurrence` (menggunakan `LocalDate.now()` dan `LocalTime.now()`).
   - `private fun applyScheduledCostume(costumeId: String, available: List<CostumeOption>)` (tidak menimpa `PREF_ACTIVE_COSTUME` dan tidak menampilkan banner toast mengganggu; tetap memakai `versionedModelUrl()` untuk kostum kustom).
   - `private fun evaluateStageSchedule(forceWallpaper: Boolean = false, forceCostume: Boolean = false)`:
     - Hitung `occurrence = currentCycleOccurrence(schedule)` dan update `activeScheduleSlotId`.
     - Untuk wallpaper: bila `forceWallpaper || shouldApplyScheduledChange(wallpaperScheduleEnabled, occurrence.cycleKey, lastWpKey)`, terapkan `resolveEffectiveWallpaperFile(...)` ke `applyStageWallpaperToController` dan update `PREF_WP_LAST_KEY` (kecuali bila dipanggil untuk sekadar menampilkan manual saat toggle OFF).
     - Untuk kostum: bila `forceCostume || shouldApplyScheduledChange(costumeScheduleEnabled, occurrence.cycleKey, lastCostumeKey)`:
       - Jika `isCallModeActive || isSpeaking || isThinking`, simpan `pendingScheduledCostumeSlotKey = occurrence.cycleKey` dan tunda.
       - Jika aman, hitung `resolveEffectiveCostumeId(...)`, panggil `applyScheduledCostume(...)` hanya jika berbeda dari `_uiState.value.remCostume`, update `PREF_COSTUME_LAST_KEY`, dan bersihkan `pendingScheduledCostumeSlotKey`.
   - `private fun syncStageScheduleTicker()`: jalankan loop coroutine `delay(60_000L)` memanggil `evaluateStageSchedule()` *hanya* saat `isForeground && (wallpaperScheduleEnabled || costumeScheduleEnabled)`.
7. Di `refreshAsistenPrefsIntoState()`: muat `stageSchedule`, set `activeScheduleSlotId`, panggil `syncStageScheduleTicker()`, dan terapkan wallpaper/kostum efektif (bila toggle ON dan slot valid, jangan menimpanya dengan `PREF_ACTIVE_COSTUME` / `asisten_wallpaper_file` mentah).
8. Hook panggilan `evaluateStageSchedule()`:
   - `setForegroundActive(active)` (`syncStageScheduleTicker()` selalu; `evaluateStageSchedule()` saat `active == true`).
   - `setAsistenTabActive(true)`.
   - Kolektor `audioManager.isSpeaking` (line 865): saat `!speaking && pendingScheduledCostumeSlotKey != null`, panggil `evaluateStageSchedule()`.
   - `endCallMode()`: saat Mode Telepon selesai, bila `pendingScheduledCostumeSlotKey != null`, panggil `evaluateStageSchedule()`.
9. Implementasikan 6 method publik `setWallpaperScheduleEnabled`, `setCostumeScheduleEnabled`, `setStageScheduleSlotTime`, `setStageScheduleSlotWallpaper`, `clearStageScheduleSlotWallpaper`, `setStageScheduleSlotCostume`:
   - Saat toggle wallpaper dimatikan -> terapkan ulang wallpaper manual (`asisten_wallpaper_file`). Saat dihidupkan -> hapus `PREF_WP_LAST_KEY` dan panggil `evaluateStageSchedule(forceWallpaper = true)`.
   - Saat toggle kostum dimatikan -> terapkan ulang kostum manual (`PREF_ACTIVE_COSTUME`). Saat dihidupkan -> hapus `PREF_COSTUME_LAST_KEY` dan panggil `evaluateStageSchedule(forceCostume = true)`.
   - Saat jam/isi slot diubah -> reset `lastKey` kategori terkait agar efek langsung terasa, bersihkan file wallpaper tak terpakai bila wallpaper berubah, dan panggil `evaluateStageSchedule(...)`.

- [ ] **Step 6: Verifikasi kompilasi dan seluruh unit test `live2d`**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.live2d.*" :app:compileDebugKotlin` (dari `android/`)
Expected: PASS tanpa error kompilasi.

- [ ] **Step 7: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/live2d/StageWallpaperStorage.kt android/app/src/test/java/com/ecosystemku/assistant/live2d/StageWallpaperStorageTest.kt android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt
git commit -m "feat(asisten): add 4-slot stage schedule evaluation and safe multi-slot wallpaper storage"
```

---

### Task 3: UI `SetelanStageScheduleSection` & Wiring `SetelanScreen` / `MainActivity`

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanStageScheduleSection.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt` (parameter, launcher wallpaper slot, sisip di kartu **Tampilan** setelah kontrol wallpaper manual sekitar line 1340, kondisi tampil slider `Redupkan Background` di line 1309)
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt` (sekitar line 892 saat memanggil `SetelanScreen(...)`)

**Interfaces:**
- Consumes: `StageScheduleConfig`, `StageScheduleSlotConfig`, `StageTimeSlot`, `StageScheduleResolver.formatMinuteOfDay`, `StageScheduleResolver.parseMinuteOfDay`, `CostumeOption`, `RemTimePickerDialog` (`ui/components/RemPickers.kt`).
- Produces:
  ```kotlin
  @Composable
  internal fun StageScheduleSection(
      schedule: StageScheduleConfig,
      activeSlotId: String?,
      availableCostumes: List<CostumeOption>,
      onToggleWallpaperSchedule: (Boolean) -> Unit,
      onToggleCostumeSchedule: (Boolean) -> Unit,
      onChangeSlotTime: (slotId: String, hour: Int, minute: Int) -> Unit,
      onPickSlotWallpaper: (slotId: String) -> Unit,
      onClearSlotWallpaper: (slotId: String) -> Unit,
      onSelectSlotCostume: (slotId: String, costumeId: String?) -> Unit
  )
  ```

- [ ] **Step 1: Implementasikan `SetelanStageScheduleSection.kt`**

- Header **`Jadwal Otomatis Panggung`** + 2 baris `Switch` (`Ganti Wallpaper Otomatis`, `Ganti Kostum Otomatis`) mengikuti token tema (`UiSans`, `AccentBlue`, `ElevatedSurface`, `BorderSubtle`, `TextPrimary`, `TextMuted`, `SemanticDanger`).
- Jika **keduanya** `false`, sembunyikan daftar 4 slot agar Setelan tetap ringkas.
- Jika minimal satu `true`, tampilkan 4 baris slot (`Pagi`, `Siang`, `Sore`, `Malam`):
  - Badge kecil **`Aktif`** bila `slot.slotId == activeSlotId`.
  - Chip jam (`formatMinuteOfDay(slot.startMinuteOfDay)`); klik membuka `RemTimePickerDialog(title = "Atur Jam ${slotEnum.label}", subtitle = "Jadwal otomatis panggung Rem", presets = ...)`, dan `onConfirm` memanggil `parseMinuteOfDay` lalu `onChangeSlotTime(slot.slotId, hour, minute)`.
  - Kontrol wallpaper (tampil saat `schedule.wallpaperScheduleEnabled`): thumbnail kecil `40.dp` dari `filesDir/stage_wallpaper/<file>` (memakai `inSampleSize = 4`), klik memanggil `onPickSlotWallpaper(slot.slotId)`, tombol hapus kecil (`Icons.Outlined.Close` atau `RestartAlt`) memanggil `onClearSlotWallpaper(slot.slotId)` jika `wallpaperFile != null`.
  - Kontrol kostum (tampil saat `schedule.costumeScheduleEnabled`): pill menampilkan nama kostum (`"Default"` bila `null`, atau `displayName` dari `availableCostumes`); klik membuka `DropdownMenu` atau `Dialog` kompak berisi `"Default (Manual)"` diikuti seluruh `availableCostumes` (bawaan `Maid`/`Swimsuit` + kostum kustom ZIP).

- [ ] **Step 2: Sambungkan ke `SetelanScreen.kt` dan `MainActivity.kt`**

- Di `SetelanScreen.kt`:
  - Tambah parameter `stageSchedule`, `activeScheduleSlotId`, dan 6 callback jadwal dengan nilai default agar preview/pemanggil lain tidak rusak.
  - Tambah `var pendingWallpaperSlotId by remember { mutableStateOf<String?>(null) }` dan `val slotWallpaperPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> ... }` yang meneruskan ke `onSetStageScheduleSlotWallpaper(slotId, uri)` lalu mereset `pendingWallpaperSlotId = null`.
  - Ubah syarat tampil slider `Redupkan Background` dari `if (stageWallpaperFile != null)` menjadi `if (stageWallpaperFile != null || stageSchedule.wallpaperScheduleEnabled)`.
  - Render `HorizontalDivider` + `StageScheduleSection(...)` tepat setelah kontrol wallpaper manual di dalam kartu **Tampilan**.
- Di `MainActivity.kt`:
  - Teruskan `stageSchedule = asistenState.stageSchedule`, `activeScheduleSlotId = asistenState.activeScheduleSlotId`, dan 6 method `asistenViewModel::...` ke `SetelanScreen(...)`.

- [ ] **Step 3: Verifikasi kompilasi Kotlin & seluruh unit test**

Run: `gradle :app:compileDebugKotlin :app:testDebugUnitTest` (dari `android/`)
Expected: PASS tanpa error/unresolved reference.

- [ ] **Step 4: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanStageScheduleSection.kt android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt
git commit -m "feat(ui): add 4-slot stage schedule controls in Setelan Tampilan"
```

---

### Task 4: Sinkronisasi Dokumentasi & Verifikasi Akhir

**Files:**
- Modify: `README.md` (bagian **Live2D Stage** & **Setelan** — tambahkan ringkasan singkat jadwal 4 slot wallpaper & kostum otomatis).

- [ ] **Step 1: Perbarui `README.md`**

Tambahkan 1–2 baris akurat pada bagian **2.A Live2D Stage** dan **4.8 Setelan (`Tampilan & Wallpaper Stage`)** yang menjelaskan fitur jadwal otomatis 4 slot (`Pagi`, `Siang`, `Sore`, `Malam`), toggle terpisah untuk wallpaper & kostum (mendukung kostum impor ZIP), serta perilaku override manual dan penundaan saat bicara/Mode Telepon.

- [ ] **Step 2: Jalankan pemeriksaan penuh (bila `gradle` tersedia) atau cek `git diff --stat`**

Run: `gradle :app:testDebugUnitTest :app:assembleDebug` (dari `android/`)
Expected: PASS.

- [ ] **Step 3: Commit dokumentasi**

```bash
git add README.md
git commit -m "docs: document 4-slot automatic wallpaper and costume schedule"
```
