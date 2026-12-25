# Desain Optimasi 7 Modul Sub-App EcosystemKu (3 Tahap)

- **Tanggal:** 2026-12-25
- **Status:** Disetujui user (sudah melewati builder check)
- **Ukuran:** Proyek (lintas 7 modul sub-app + fondasi Room DB, state management, network, dan UI modularisasi)
- **Pendekatan Terpilih:** Pendekatan A (Layered 3-Phase + Sliced `StateFlow` di `AsistenViewModel` + `SubAppSnapshotLoader`) + **Opsi 1A** (Full-history indexed DAO per permukaan `CuciMoney+`) + **Opsi 2A** (Pagination kronologis per kuartal + penomoran global `Bab`/`Hal.` asli di `Kronik`)
- **Referensi Preseden:** Commit `b68f31e` (*perf,refactor(rem): optimize pipeline, harden Room migrations, modularize UI/VM, and tighten write consent*)

---

## 1. Intent & Latar Belakang (Why)

Commit `b68f31e` telah mengoptimasi inti asisten AI Rem (`RemPromptBuilder`, `RemChatOrchestrator`, `TtsAudioManager`, `AsistenViewModel`, `SetelanScreen`, Live2D `stage.js`, dan hardening migrasi Room). Namun **7 modul sub-app lokal** (`Daily OS`, `CuciMoney+`, `IdeKu`, `Kronik`, `LinkKu`, `KontenKu`, `Hesych`, total ~37 ribu baris) belum mendapat siklus optimasi menyeluruh.

Audit codebase mengidentifikasi masalah nyata di seluruh lapisan:
1. **State & Observation Overhead:** `AsistenViewModel.kt` (L1111–1316) dan `AssistOverlayViewModel.kt` (L370–445) melakukan *eager full-table observation* atas 14 Room `Flow` dari 6 modul sejak startup ke satu monolithic `AsistenUiState` yang di-collect di root `MainActivity.kt` (L132). Selain itu terdapat penggabungan flow bertipe `List<Any>` + `@Suppress("UNCHECKED_CAST")`.
2. **Database Indexing:** Entitas Room di 6 modul non-Hesych belum memiliki `@Index` (Room `v22`), sehingga query filter/sort penting jatuh ke `SCAN TABLE` + `USE TEMP B-TREE FOR ORDER BY`.
3. **Keamanan & Memori Network (`LinkKu`):** `LinkkuMetaClient.loadBitmap()` memakai `httpClient` biasa (bukan `safeUrlClient` anti-SSRF), tidak membatasi ukuran download (`resp.body?.bytes()`), tidak melakukan *downsampling* `inSampleSize`, dan memakai `LruCache<String, Bitmap>(48)` berbasis jumlah entri (bukan byte) -> risiko SSRF dan lonjakan heap/OOM dari `og:image` beresolusi besar.
4. **Main-Thread Blocking Disk I/O:** 5 modul (`CuciMoney+`, `Daily OS`, `IdeKu`, `Kronik`, `LinkKu`) masih menjalankan `ContentResolver.openInputStream`/`openOutputStream` + `.readText()`/`.write()` SAF langsung pada UI thread (`Main` / `rememberCoroutineScope()`).
5. **CPU & Alokasi:** `DailyOsModels.kt` menjalankan loop hingga `3.650` hari yang memanggil `LocalDate.parse(dateStr)` + `activeHabits.filter` per iterasi, serta masih mengalokasikan `DateTimeFormatter`/`Regex` inline di beberapa helper. `HesychViewModel.kt` men-dekripsi ulang seluruh vault AES-256-GCM tiap kali satu baris berubah dan membuat `OkHttpClient` terpisah.
6. **Draw-Phase Canvas Allocations:** `CuciMoneyWalletCards.kt`, `CuciMoneyTabsSecondary.kt`, dan `KronikThemes.kt` belum memakai `Modifier.drawWithCache` (`0` pemakaian); `Path()` dan `Brush` dialokasikan langsung pada draw pass. `AppsHubScreen.kt` (L159–161) memakai key `remember(cuciMoneyState)` yang terlalu lebar sehingga toggle `visibility` memicu ulang scan transaksi.
7. **Resilience AI Client:** `DailyOsAiClient` masih mengandalkan `stripJsonFences` (belum memakai `DirectLlmClient.extractFirstValidJsonElement` seperti `KontenKuAiClient`), dan `IdekuAiClient`/`KronikMoodClient` belum memakai `unwrapThinkAndCodeFence`.
8. **Maintainability & Recomposition Scope:** Sejumlah `@Composable` utama tumbuh menjadi 500–852 LOC (`LinkkuScreen`, `AnalisisTabContent`, `AddEditTransactionModal`, `BukuTabContent`, `KronikScreen`, `DailyOsScreen`, `KontenKuScreen`).

User menginginkan **seluruh lapisan dioptimasi dalam 3 tahap terstruktur** dengan risiko regresi minimal.

---

## 2. Goals, Non-Goals, & Anti-Goals

### Goals
- Mengeliminasi *eager full-table observation* 6 modul di cold-start (`AsistenViewModel` & `AssistOverlayViewModel`) dan mengisolasi emisi state per modul agar perubahan di satu modul tidak memicu emission `AsistenUiState` global.
- Menambahkan secondary B-tree `@Index` di 6 modul via satu kali migrasi Room (`v22 -> v23`) yang teruji.
- Menutup celah SSRF dan batas memori bitmap di `LinkkuMetaClient`.
- Menghilangkan seluruh blocking SAF disk I/O dari UI thread di 5 modul.
- Memangkas beban CPU pada kalkulasi streak/stats `DailyOsModels` serta dekripsi ulang `HesychViewModel` + menyatukan pool `OkHttpClient`.
- Menghilangkan alokasi `Path`/`Brush` per frame pada `Canvas` di `CuciMoney+` dan `Kronik`, serta mempersempit `remember` key di `AppsHubScreen`.
- Menyeragamkan resiliensi parsing LLM di `DailyOsAiClient`, `IdekuAiClient`, dan `KronikMoodClient`.
- Memecah `@Composable` >500 LOC mengikuti pola modular `b68f31e` dan membatasi muatan riwayat besar (`cuci_transactions`, `kronik_entries`) tanpa mengorbankan akurasi saldo, analisis, atau backup.

### Non-Goals
- **Tidak ada redesign visual atau perubahan UX/fitur** — seluruh tampilan, tema, alur kerja, dan fitur 7 modul harus terasa identik secara fungsional.
- **Tidak memecah 6 modul menjadi 6 `AndroidViewModel` mandiri** pada inisiatif ini (keputusan Pendekatan A; struktur slice `StateFlow` yang dihasilkan tetap memudahkan ekstraksi `ViewModel` di masa depan bila dibutuhkan).
- **Tidak menambah dependency eksternal baru** (tidak menambahkan Coil, Paging 3, Hilt, dll. — seluruh optimasi memakai API Android/Kotlin/Room/Compose yang sudah ada).
- **Tidak mengubah format Ecosystem ZIP v3, Cloud Backup, atau protokol tag/tool chat Rem.**

### Anti-Goals (Kondisi Gagal Meski Kompilasi Lolos)
- Kehilangan data user atau rusaknya trigger FTS4 saat migrasi Room `v22 -> v23`.
- Konteks sub-app menjadi kosong/stale saat Rem menjawab chat, menjalankan Future-Self Stress Test, atau menjawab dari Assist Overlay (karena flow `WhileSubscribed` belum dikoleksi ketika user berada di tab Asisten).
- Terputusnya sinkronisasi lintas-modul: `IdeKu <-> CuciMoney+` (wishlist & realisasi), `LinkKu -> KontenKu` (Simpan ke Bank Hook), `IdeKu -> KontenKu` (Jadikan Konten), dan `KontenKu -> Daily OS` (Kirim ke Daily OS).
- Kebocoran data sensitif `Hesych` di memori setelah vault dikunci (`lock()` / `onCleared()`) akibat cache dekripsi tidak dibersihkan.
- Terpotongnya hasil export CSV/JSON, total saldo dompet, atau analisis `Semua Waktu` di `CuciMoney+` akibat query windowed pada daftar riwayat.
- Perubahan visual atau artefak rendering pada kartu dompet `CuciMoney+`, grafik spline `Analisis`, atau 11 tema kertas `Kronik`.

---

## 3. Batasan Teknis & Lingkungan (Constraints)

- **Stack:** Android Native (`compileSdk = 35`, `minSdk = 26`), Kotlin `2.0.21` (`kotlin-compose` plugin — **Strong Skipping Mode sudah aktif secara default**), Compose BOM `2024.10.01`, Room `2.6.1` (`exportSchema = true`, `room.schemaLocation = "$projectDir/schemas"`), OkHttp `4.12.0`, `kotlinx.serialization` `1.7.3`.
- **Zero New Dependencies:** Tidak boleh menambah dependensi Gradle baru di `libs.versions.toml` / `build.gradle.kts`.
- **Verifikasi:** Setiap tahap harus lulus `./gradlew :app:testDebugUnitTest` (unit test JVM) dan menjaga kompatibilitas instrumented migration test `AssistantDatabaseMigrationTest` (`v1 -> v23` dan `v22 -> v23`).
- **Dokumentasi:** Sinkronisasi `README.md` (versi Room `v23`, struktur file modul, ringkasan optimasi) dilakukan setelah implementasi tuntas sesuai aturan dokumentasi repositori.

---

## 4. Pendekatan yang Dipertimbangkan (Approaches)

| Pendekatan | Ringkasan | Trade-Off |
| --- | --- | --- |
| **Pendekatan A *(Dipilih)*** | **Layered 3-Phase + Sliced `StateFlow` di `AsistenViewModel` + `SubAppSnapshotLoader`** | Risiko regresi lintas-modul paling rendah, migrasi Room cukup sekali (`v22 -> v23`), high-ROI perf/security selesai di Tahap 1, wiring `Asisten*Actions.kt` dan sinkronisasi antar-modul tetap terpadu. Kekurangan: `AsistenViewModel` masih mengoordinasi flow sub-app (belum menjadi 6 VM terpisah). |
| **Pendekatan B** | **Full Per-Module `ViewModel` (7 `ViewModel` mandiri seperti `Hesych`)** | MVVM paling bersih dan memangkas ribuan baris dari `AsistenViewModel.kt`, namun merombak `Asisten*Actions.kt`, seluruh entry point `MainActivity.kt`, dan sinkronisasi dua arah antar-modul sekaligus -> risiko regresi & durasi jauh lebih tinggi. |
| **Pendekatan C** | **Vertical Module-by-Module Rollout** | Mudah di-QA per modul tiap akhir tahap, namun buruk untuk fondasi bersama: skema Room berisiko bump berkali-kali dan bottleneck `AsistenUiState` baru terurai di tahap akhir. |

**Alasan Pemilihan:** User memilih **Pendekatan A** agar seluruh lapisan teroptimasi dalam 3 tahap bersih dengan satu kali migrasi DB, manfaat performa/keamanan terasa sejak Tahap 1, dan risiko regresi lintas-modul tetap terkendali.

---

## 5. Spesifikasi 3 Tahap (Keputusan Arsitektur)

### Tahap 1 — Fondasi DB, Keamanan, Threading, CPU, & AI Client

#### 1.1 Room `v22 -> v23` (`@Index` + `MIGRATION_22_23`)
Tambahkan anotasi `indices = [...]` pada entitas berikut dan naikkan `AssistantDatabase` ke `version = 23`:

| Tabel / Entity | Indeks Baru (`@Index`) | Query Utama yang Dipercepat |
| --- | --- | --- |
| `cuci_transactions` (`CuciTransactionEntity`) | `["bookId", "date", "createdAt"]`, `["bookId", "accountId", "date"]`, `["bookId", "categoryId"]`, `["transferPair"]`, `["accountId"]` | Query riwayat per buku/periode (`Buku`, `Analisis`, `Search`), kurva saldo 6 bulan (`AccountDetailModal` — Opsi 1A), hitungan/drill-down kategori (`CategoryTransactionsModal`/`CategoryModal` — Opsi 1A), & transfer pair |
| `cuci_master_budgets` (`CuciMasterBudgetEntity`) | `["bookId", "year", "month"]` | `observeMasterBudgets`, pencarian budget aktif per buku & bulan |
| `dailyos_todos` (`DailyOsTodoEntity`) | `["done", "deadline", "sortOrder"]` | `observeTodos`, filter aktif/deadline & sort |
| `kronik_entries` (`KronikEntryEntity`) | `["isArchived", "date"]`, `["isArchived", "pinned", "date"]` | Pagination kronologis kuartal & ringkasan tanggal global (`Opsi 2A`), `getByDate`, serta `getVisibleEntries` (pinned-first untuk konteks Rem) |
| `linkku_links` (`LinkkuLinkEntity`) | `["isPrivate", "ts"]` | `observeAllLinks`, `getPublicLinks` |
| `ideku_ideas` (`IdekuIdeaEntity`) | `["type", "status"]` | Filter Idea/Wishlist & status fokus |
| `content_items` (`ContentItemEntity`) | `["scheduledDate", "status"]`, `["updatedAt"]` | `observeItems`, jadwal kalender & pipeline status |

- `MIGRATION_22_23` menjalankan `CREATE INDEX IF NOT EXISTS` dengan nama indeks default Room (`index_<tableName>_<col1>_<col2>...`) agar cocok 100% dengan validasi skema Room.
- Tambahkan `MIGRATION_22_23` ke `AssistantDatabase.ALL_MIGRATIONS`.
- Perbarui `AssistantDatabaseMigrationTest` untuk memverifikasi `v22 -> v23` dan `v1 -> v23` (keberadaan seluruh indeks baru di `sqlite_master` dan keutuhan 7 tabel FTS4 + data lama).
- Tambahkan juga query agregat ringan di `DailyOsDao`: `@Query("SELECT COALESCE(MAX(sortOrder), -1) FROM dailyos_todos") suspend fun getMaxTodoSortOrder(): Int` untuk menggantikan full-table load `dailyOsDao.getAllTodos().maxOfOrNull { it.sortOrder }` di `AsistenViewModel.kt:3705`.

#### 1.2 Hardening & Memory Budget `LinkkuMetaClient`
Pada `data/network/LinkkuMetaClient.kt`:
- **SSRF & Redirect Guard di `loadBitmap(url)`:** Validasi awal via `UrlSafetyFilter.validatePublicHttpUrl(url)`. Eksekusi permintaan lewat `safeUrlClient` (bukan `httpClient`) dengan loop redirect manual hingga `MAX_REDIRECT_HOPS` (3) di mana setiap hop `Location` di-resolve dan divalidasi ulang lewat `UrlSafetyFilter`.
- **Content-Type & Byte Cap:** Terima respons sukses dengan `Content-Type` kosong atau diawali `image/`. Baca body memakai helper stream berbatas (`readBoundedBytes`, maksimal **4 MiB**; jika melebihi batas, hentikan dan kembalikan `null` tanpa mengalokasikan sisa stream).
- **Two-Pass Downsampling (`inSampleSize`):** Jalankan `BitmapFactory.decodeByteArray` dengan `inJustDecodeBounds = true` untuk membaca dimensi asli, hitung `inSampleSize` pangkat 2 agar sisi terpanjang mendekati target thumbnail UI (`512 px`), lalu decode ulang dengan `inSampleSize` tersebut. Ekstrak kalkulasi `inSampleSize` & validasi batas byte ke fungsi murni agar bisa di-unit-test di JVM.
- **Byte-Bounded `LruCache`:** Ganti `LruCache<String, Bitmap>(48)` menjadi budget **8 MiB** (`maxSize = 8 * 1024` dalam KB) dengan override `sizeOf(key, value) = (value.allocationByteCount / 1024).coerceAtLeast(1)`.
- **Regex Hoist:** Pindahkan pola YouTube ID di `extractYoutubeId()` ke `private val YOUTUBE_ID_REGEX` di `companion object`.

#### 1.3 Offloading SAF Disk I/O ke `Dispatchers.IO` (5 Modul)
Buat helper kecil bersama (mis. `SafFileIo` di `ui/apps/SafFileIo.kt` atau utilitas paket `data/local/`) yang mengeksekusi `contentResolver.openInputStream`/`openOutputStream` + UTF-8 read/write di dalam `withContext(Dispatchers.IO)`, lalu migrasikan seluruh SAF export/import di:
- `CuciMoneyScreen.kt` (CSV export, JSON backup export, JSON restore import)
- `DailyOsScreen.kt` (JSON export & import)
- `IdekuScreen.kt` (JSON export & import)
- `KronikScreen.kt` (JSON export & import)
- `LinkkuScreen.kt` (JSON export & import)

*(Acuan: pola `withContext(Dispatchers.IO)` yang sudah diterapkan di `HesychExtraSheets.kt`.)* Seluruh update state UI dan toast tetap terjadi di Main thread setelah `withContext(Dispatchers.IO)` selesai.

#### 1.4 Optimasi CPU & Alokasi `DailyOsModels`
Pada `ui/apps/dailyos/DailyOsModels.kt` dan `DailyOsScreen.kt`:
- Tambahkan helper overload tanpa parsing ulang string:
  - `isHabitScheduled(activeDays: Set<Int>, dayOfWeek: Int): Boolean`
  - `isHabitScheduled(habit: DailyOsHabitEntity, date: LocalDate): Boolean`
- Optimasi `calculateOverallStreak` & `calculateHabitStreak`:
  - Pra-parse `activeDays: Set<Int>` dan `history: Map<String, List<DailyOsHistoryLog>>` **sekali** per habit sebelum masuk loop.
  - Hitung `earliestLogDate` dari seluruh tanggal ber-log tidak kosong; jika `cur.isBefore(earliestLogDate)`, keluar lebih awal (`return streak`) karena tidak mungkin ada hari beraktivitas lebih tua dari `earliestLogDate` — matematis 100% ekuivalen dengan loop `3.650` / `365` hari tetapi berbiaya proporsional terhadap rentang data riil.
  - Eliminasi alokasi `activeHabits.filter { ... }` per hari dengan iterasi langsung memakai `dayOfWeekNum(cur)` dan `Set<Int>` pra-parse.
- Optimasi `calculate7DayAvgPct`, `calculateTrendPoints`, `getHabitStats30Days`, dan `buildSummaryMarkdown`:
  - Pra-parse `subTasks`/`activeDays`/`history` sekali per habit; jangan panggil `calculateHabitStreak(h, today)` ulang di `getHabitStats30Days` tanpa memanfaatkan `hist`/`activeDays` yang sudah di-parse; hindari `LocalDate.parse(ds)` di dalam loop ketika objek `LocalDate` sudah tersedia.
  - Hoist seluruh `DateTimeFormatter.ofPattern(...)` (`fmtMonthYear`, `fmtTrendShort`, `fmtTrendLong`, `fmtLongDate`) dan `Regex` (`REGEX_NEWLINE_WS`, `REGEX_ISO_DATE_PREFIX`) ke properti `private val` pada `DailyOsHelpers`.
  - Ganti `DateTimeFormatter.ofPattern("MMMM yyyy", idLocale)` inline di `DailyOsScreen.kt:1844` dan `SimpleDateFormat` di `AppsHubScreen.kt:111` dengan `DateTimeFormatter` statis thread-safe.
- Unit test JVM baru untuk memverifikasi 100% kesetaraan hasil streak, 7-day avg, trend points, 30-day stats, dan summary markdown (termasuk edge case habit kosong, hari libur, dan streak panjang).

#### 1.5 Penyeragaman Resilience AI Client Modul
- **`DailyOsAiClient`:** Ganti parsing JSON mentah `stripJsonFences` pada `analyzeCoachMemory`, `parseSmartTodo`, dan `recommendSmartTodos` dengan `DirectLlmClient.extractFirstValidJsonElement(raw, json)` agar kebal terhadap prolog/epilog teks dan blok `<think>...</think>`. Ekstrak helper internal `mapFailureMessage` / parser JSON agar konsisten.
- **`IdekuAiClient` & `KronikMoodClient`:** Lewatkan output teks via `DirectLlmClient.unwrapThinkAndCodeFence(raw)` agar tag reasoning `<think>` tidak bocor ke hasil `Perkaya`/`Breakdown` maupun mengganggu pencocokan 7 mood `Kronik`.
- Unit test JVM untuk `DailyOsAiClient`, `IdekuAiClient`, dan `KronikMoodClient` mencakup payload dengan blok `<think>`, prolog/epilog teks, dan error kuota.

---

### Tahap 2 — State Isolation, Render Pipeline, & `Hesych`

#### 2.1 Isolasi 6 Slice `StateFlow` + `SubAppSnapshotLoader`
- **Pecah `AsistenUiState`:** Hapus `kronikEntries`, `linkkuState`, `cuciMoneyState`, `idekuState`, `dailyOsState`, dan `kontenKuState` dari `AsistenUiState`.
- **Ekspos 6 `StateFlow` Independen di `AsistenViewModel`:**
  - `kronikEntriesState: StateFlow<List<KronikEntryEntity>>`
  - `linkkuState: StateFlow<LinkkuUiState>`
  - `cuciMoneyState: StateFlow<CuciMoneyUiState>`
  - `idekuState: StateFlow<IdekuUiState>`
  - `dailyOsState: StateFlow<DailyOsUiState>`
  - `kontenKuState: StateFlow<KontenKuUiState>`
  - Masing-masing memakai `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)` dengan `MutableStateFlow` kecil untuk preferensi masing-masing modul (`cuciPrefsFlow`, `dailyOsPrefsFlow`, `idekuPrefsFlow`, `linkkuPrefsFlow`), menggantikan `refresh*PrefsIntoState()` yang sebelumnya menulis ke `_uiState`.
  - Pastikan inisialisasi default/seeding (`seedCuciMoneyIfNeeded()`, seeding kategori `LinkKu`) dijalankan satu kali aman (`Mutex` / flag `AtomicBoolean`) baik saat flow dikoleksi pertama kali maupun saat `SubAppSnapshotLoader` dipanggil sebelum user pernah membuka tab `Apps`.
  - Ganti `listOf(books, accounts, categories, members)` + `@Suppress("UNCHECKED_CAST")` dengan data class `CuciMoneyPrimaryDbBundle(books, accounts, categories, members)`.
- **Scoped Collection di `MainActivity.kt` & `AppsHubScreen.kt`:**
  - `MainActivity.kt` hanya meng-collect `asistenViewModel.uiState` untuk shell utama/Asisten/Setelan.
  - Blok `if (selectedTab == AppTab.APPS)` dan tiap overlay `if (showKronik)` / `if (showLinkku)` / `if (showCuciMoney)` / `if (showIdeku)` / `if (showDailyOs)` / `if (showKontenKu)` meng-collect hanya `StateFlow` yang mereka pakai via `collectAsStateWithLifecycle()`.
  - Di `AppsHubScreen.kt` (L159–161), persempit `remember` key menjadi `(cuciMoneyState.books, cuciMoneyState.accounts, cuciMoneyState.transactions, cuciMoneyState.currentBookId)` agar toggle `visibility` tidak mengulang `activeBookBalance` dan `activeBookTodayExpense`.
- **`SubAppSnapshotLoader` untuk Pipeline AI, Stress Test, & Assist Overlay:**
  - Buat `SubAppSnapshotLoader` (di `domain/asisten/SubAppSnapshotLoader.kt`) dengan `suspend fun loadContext(): SubAppContextSnapshot` (dan loader parsial per modul bila dibutuhkan) yang membaca langsung dari Room DAOs + `SharedPreferences` pada `Dispatchers.IO` (`kronikDao.countVisible()` untuk `totalKronikCount`, tanpa menarik seluruh body jurnal).
  - Pada `RemChatOrchestrator`:
    - `OrchestratorUiCallbacks.getSnapshot()` tetap sinkron & super-ringan (hanya membawa field UI/config asisten seperti `profileName`, `isMuted`, `currentExpression`, `toolCallMode`, dll., tanpa 6 state sub-app).
    - `RemChatOrchestrator` memuat `SubAppContextSnapshot` lewat `SubAppSnapshotLoader` secara *on-demand* pada awal giliran (di-cache di `PromptTurnCache` selama putaran `step 0..8`, dan di-invalidate otomatis jika ada write tool/tag yang memutasi modul dalam putaran tersebut).
  - Pada `AssistOverlayViewModel`: hapus seluruh 14 Room collector sub-app (`cuciMoneyDao`, `idekuDao`, `dailyOsDao`, `kontenKuDao`, dll.) dan gunakan `SubAppSnapshotLoader` melalui `AsistenPipelineFactory` yang sama -> memangkas drastis startup latency & memori `RemAssistOverlayActivity`.
  - Pada `AsistenViewModel.buildStressTestSnapshot` dan helper AI `Daily OS`/`KontenKu`: baca langsung via `SubAppSnapshotLoader` / DAO (`kontenKuDao.getProfileOnce()`) agar tidak bergantung pada apakah flow UI sedang aktif atau sudah unsubscribe.
  - Perbarui `AsistenSubAppActionsDeps` agar aksi sub-app membaca state prefs/slice terbaru secara langsung tanpa lewat `_uiState`.

#### 2.2 Optimasi Draw Phase `Canvas` (`Modifier.drawWithCache`)
Audit & migrasikan blok `Canvas(...)` yang mengalokasikan `Path` / `Brush` per draw pass ke `Modifier.drawWithCache { ... onDrawBehind { ... } }` di:
- `ui/apps/cucimoney/CuciMoneyWalletCards.kt` (pola latar kartu, gelombang, pita, ikon vektor ber-`Path`)
- `ui/apps/cucimoney/CuciMoneyTabsSecondary.kt` (spline cashflow 6 bulan, area fill gradient, ring gauge / ikon)
- `ui/apps/kronik/KronikThemes.kt` (10+ latar cover & tekstur kertas)
- `ui/apps/dailyos/DailyOsScreen.kt` (`ConsistencyTrendCanvas`)

Syarat: objek `Path` & `Brush` hanya dibangun ulang saat `size` atau input data/tema berubah; output visual 1:1 dengan implementasi saat ini.

#### 2.3 Optimasi `HesychViewModel` & Shared `OkHttpClient`
- **Shared `OkHttpClient`:** Sediakan satu `OkHttpClient` induk di `EcosystemKuApp` (atau objek `AppHttpClient` singleton dengan connection pool & dispatcher tunggal). `ChatSseClient` dan `HesychViewModel` (untuk `HesychBreachChecker`) sama-sama menurunkan client-nya via `sharedClient.newBuilder().connectTimeout(...).readTimeout(...).build()` sehingga berbagi connection pool, thread pool, dan TLS session cache.
- **Incremental Decryption Cache di `HesychViewModel`:**
  - Simpan cache in-memory `Map<Long, Pair<HesychItemEntity, HesychVaultItem>>` (protected oleh lock / confined di coroutine collector) saat vault dalam keadaan terbuka (`activeDek != null`).
  - Saat `dao.observeItems()` emit list `rows`, untuk tiap `row`: jika `cache[row.id]?.first == row` (perbandingan struktural semua kolom ciphertext & metadata), gunakan ulang `HesychVaultItem` dari cache tanpa menjalankan ulang `AES-256-GCM`; hanya baris baru atau berubah yang didekripsi via `repo.decryptRow(dek, row)`. Buang entri cache yang ID-nya sudah tidak ada di `rows`.
  - **Jaminan Keamanan:** Panggil `decryptedCache.clear()` secara wajib di `lock()`, `changeMasterPassword()`, saat `activeDek == null`, dan di `onCleared()`.
- Unit test JVM untuk perilaku cache hit/miss, invalidasi saat ciphertext berubah, penghapusan entri terhapus, dan pembersihan total saat lock.

---

### Tahap 3 — Modularisasi UI & Skalabilitas Query Riwayat

#### 3.1 Modularisasi Composable >500 LOC (Pola `b68f31e`)
Pecah file/fungsi `@Composable` besar menjadi unit terfokus di dalam package modul masing-masing, tanpa mengubah signature publik `*Screen(...)` yang dipanggil `MainActivity.kt`:
- **`LinkKu`:** `LinkkuScreen.kt` (2.274L, fungsi utama 852L) -> pisahkan screen host, drawer/list/card components (`LinkkuComponents.kt`), dan dialogs/sheets (`LinkkuDialogs.kt`).
- **`Daily OS`:** `DailyOsScreen.kt` (2.648L) -> pisahkan screen host + tab (`DailyOsHabitTab.kt`, `DailyOsTodoTab.kt`, `DailyOsStatsTab.kt`, `DailyOsAiTab.kt`).
- **`CuciMoney+`:** pecah fungsi 519–726L di `CuciMoneyTabsPrimary.kt` (`BukuTabContent`, `AddEditAccountModal`), `CuciMoneyTabsSecondary.kt` (`AnalisisTabContent`), dan `CuciMoneyTransactionModal.kt` (`AddEditTransactionModal`) menjadi sub-composable per seksi/form/chart.
- **`Kronik`:** `KronikScreen.kt` (1.889L) -> pisahkan screen host, cover & spread (`KronikSpreadView.kt`), dan editor (`KronikEditorView.kt`).
- **`KontenKu`:** `KontenKuScreen.kt` (2.042L) & `KontenKuModals.kt` (1.838L) -> pisahkan per tab (`Dapur`, `Jadwal`, `Profil`) dan kelompok modal (`KontenKuEditorModals.kt`, `KontenKuAiModals.kt`).

Target panduan: fungsi `@Composable` utama berada di kisaran `< 250–300` baris dengan parameter eksplisit agar *recomposition restart scope* terisolasi dan kompilasi inkremental lebih cepat.

#### 3.2 Skalabilitas Query Riwayat Besar (Windowed Load Tanpa Paging 3)
Fokus pada 2 tabel yang tumbuh tanpa batas seiring waktu (`cuci_transactions` dan `kronik_entries`):
- **`CuciMoney+` *(Keputusan User: Opsi 1A — Dedicated Indexed DAO per Permukaan Historis)*:**
  - Pertahankan saldo akun (`cuci_accounts.balance`) sebagai sumber kebenaran saldo (sudah dikelola atomik oleh DAO).
  - Flow default `cuciMoneyState` dibatasi ke jendela transaksi buku aktif/periode aktif agar heap tetap konstan dan tidak memuat seluruh tabel lintas buku secara terus-menerus.
  - **Seluruh permukaan historis** berikut menggunakan query `CuciMoneyDao` terindeks tersendiri (memanfaatkan indeks `v23`: `["bookId", "date", "createdAt"]`, `["bookId", "accountId", "date"]`, `["bookId", "categoryId"]`):
    1. `BukuTabContent`: query per `bookId` + rentang tanggal bulan aktif (`viewMonth`/`viewYear`), cashflow dompet bulanan, dan progres budget kustom (`startDate..endDate`).
    2. `AccountDetailModal`: query per `(bookId, accountId, startDate..endDate)` untuk stepper bulan dan rekonstruksi kurva saldo 6 bulan yang 100% akurat.
    3. `AnalisisTabContent`, `CategoryTransactionsModal`, dan `BudgetDetailSheet`: query/agregasi per periode (`MONTH` 6-bulan spline, `YEAR` 12-bulan spline, `ALL` semua waktu) serta drill-down kategori/budget.
    4. `SearchTransactionsModal`: pencarian SQL lintas seluruh buku aktif berdasarkan judul/kategori/akun (tidak terpotong window).
    5. `LainnyaTabContent` & `CategoryModal`: query `COUNT(*)` terindeks untuk total transaksi dan jumlah pemakaian per kategori saat konfirmasi hapus.
    6. **Export CSV & Backup/Restore JSON:** selalu membaca data lengkap langsung dari `CuciMoneyDao`.
- **`Kronik` *(Keputusan User: Opsi 2A — Pagination Kronologis Kuartal + Penomoran Global Asli)*:**
  - Query daftar tampilan Kronik mengurutkan secara **murni kronologis berdasarkan `date`** (`WHERE isArchived = 0`, tanpa `pinned DESC`, memanfaatkan `@Index(["isArchived", "date"])`) dan memotong pada **batas kuartal 3-bulanan utuh** (mis. memuat N kuartal terbaru atau minimal ambang ~200 entri lalu diperluas sampai batas awal kuartal tersebut, dan tombol *"Muat bab lebih lama"* menambah kuartal berikutnya). Dengan cara ini entri `pinned` dari tahun lama tidak pernah tertarik sendirian memecah babnya.
  - Tambahkan query metadata ringan (`SELECT date, createdAt FROM kronik_entries WHERE isArchived = 0` tanpa kolom `content` markdown) untuk menghitung jumlah total `BAB`, jumlah total `HAL`, offset angka Romawi (`Bab VI–VIII`), dan offset nomor halaman global (`Hal. 301..500`).
  - Perluas `KronikHelpers.groupEntriesIntoChapters(...)` agar mendukung `startChapterIndex` dan `startPageNumber` sehingga header, penomoran `Bab`, dan `Hal.` **100% asli dan stabil** sebelum bab lama dimuat (perbarui `KronikChaptersTest` untuk menguji offset ini).
  - Export JSON dan pencarian FTS4 tetap mengakses seluruh tabel via `KronikDao`.

---

## 6. Keputusan Teknis Agen & Yang Diserahkan ke Builder

### Keputusan Teknis yang Diambil Agen (Untuk Ditinjau User)
- **Batas keamanan & memori `LinkkuMetaClient`:** cap unduh `4 MiB`, target downsample `512 px` via two-pass `inSampleSize`, `LruCache` budget `8 MiB` (`allocationByteCount / 1024`), dan validasi tiap hop redirect hingga `MAX_REDIRECT_HOPS = 3`.
- **Timeout flow slice:** `SharingStarted.WhileSubscribed(5_000)` pada 6 `StateFlow` modul di `AsistenViewModel` agar tahan rotasi/switch singkat tetapi langsung lepas saat tidak dipakai.
- **Dual index `kronik_entries` di `v23`:** mempertahankan `@Index(["isArchived", "pinned", "date"])` di samping `@Index(["isArchived", "date"])` agar query konteks Rem (`getVisibleEntries` pinned-first) dan pagination kronologis Kronik (Opsi 2A) keduanya terindeks penuh.
- **Kunci cache dekripsi `HesychViewModel`:** memakai kesetaraan struktural `HesychItemEntity` (`data class`) sebagai kunci diff agar perubahan kolom ciphertext maupun metadata selalu terdeteksi, dengan `clear()` wajib di `lock()`, `changeMasterPassword()`, `activeDek == null`, dan `onCleared()`.
- **Query agregat `DailyOsDao.getMaxTodoSortOrder()`:** ikut dimasukkan di Tahap 1.1 untuk menghilangkan full-table read `getAllTodos()` di `AsistenViewModel.kt:3705`.

### Diserahkan ke Builder (What's Left to the Builder)
- Penamaan final file pecahan di Tahap 3 sepanjang mengikuti konvensi penamaan package `ui/apps/<modul>/` yang sudah ada.
- Ambang jumlah kuartal awal / ukuran inkremen *"Muat bab lebih lama"* di Kronik (acuan: muat kuartal terbaru hingga minimal ~200 entri lalu perluas ke awal kuartal tersebut) serta strategi pemuatan async/state ringan di modal historis `CuciMoney+`.
- Pemecahan commit granular di dalam masing-masing tahap (selama setiap tahap diakhiri dengan build & test hijau penuh).
- Pemilihan struktur test fixture (pure JVM fake/helper) untuk test unit baru di Tahap 1–3.

---

## 7. Strategi Verifikasi & Rollout

- Eksekusi dilakukan berurutan: **Tahap 1 -> Verifikasi -> Tahap 2 -> Verifikasi -> Tahap 3 -> Verifikasi + Sync `README.md`**.
- Gate setiap tahap:
  1. `./gradlew :app:testDebugUnitTest` lulus 100% (termasuk seluruh test lama + test unit baru untuk fitur yang disentuh).
  2. `./gradlew :app:assembleDebug` (atau `compileDebugKotlin` + `compileDebugAndroidTestKotlin`) bersih tanpa error dan tanpa `@Suppress("UNCHECKED_CAST")` baru.
  3. Untuk Tahap 1: validasi file skema Room `23.json` yang dihasilkan KSP cocok 1:1 dengan pernyataan `CREATE INDEX IF NOT EXISTS` pada `MIGRATION_22_23` (termasuk 5 indeks `cuci_transactions` dan 2 indeks `kronik_entries`).
  4. Untuk Tahap 2: verifikasi manual/otomatis bahwa chat Rem, Assist Overlay, Future-Self Stress Test, dan seluruh sinkronisasi lintas-modul menerima data sub-app segar walau user belum membuka tab `Apps`.
  5. Untuk Tahap 3: verifikasi kurva saldo 6 bulan `AccountDetailModal`, pencarian seluruh buku `SearchTransactionsModal`, `Analisis` `MONTH`/`YEAR`/`ALL`, serta penomoran global `Bab`/`Hal.` Kronik sebelum dan sesudah *"Muat bab lebih lama"*.
