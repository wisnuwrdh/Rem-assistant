# Design Spec: Future-Self Stress Test

**Tanggal:** 2026-12-13  
**Status:** Siap Direview & Disetujui  
**Ukuran Pekerjaan:** Project (Pure-Kotlin Simulation Engine + Integrasi Pipeline Chat/Tool/Skill + Pintu 0-Token di 3 Modul UI + Unit Tests)

---

## 1. Intent & Latar Belakang (The Why)

Modul produktivitas di Rem (`CuciMoney+`, `Daily OS`, `IdeKu`, `Kronik`, `KontenKu`, dan `Otak Digital`) saat ini mencatat kondisi masa lalu dan status saat ini. Di percakapan, `RemSkillSelector` sudah memiliki frasa seperti `"mampu beli"` dan `"worth it"`, namun masih mengandalkan tebakan teks LLM dari ringkasan prompt singkat.

**Future-Self Stress Test** mengubah Rem dari pencatat masa lalu menjadi **alat uji dampak sebelum keputusan diambil**. Sebelum pengguna membeli barang wishlist mahal, menambah langganan rutin, memulai proyek baru, menaikkan target produksi konten, atau mengambil trade-off uang vs waktu, Rem menghitung *baseline* nyata 60 hari terakhir secara deterministik di perangkat (0-token) lalu memproyeksikan efek domino ke 30–90 hari ke depan di zona **Aman (Hijau)**, **Tertarik Mundur (Kuning)**, atau **Risiko Tumbang (Merah)**.

---

## 2. Goals, Non-Goals, & Anti-Goals

### Goals
- Menyediakan **1 mesin simulasi pure-Kotlin deterministik** (`FutureStressTestEngine`) yang 100% dapat diuji dengan JVM unit test tanpa dependensi Android framework.
- Mencakup **4 tipe keputusan** secara terpadu:
  1. **Finansial & Wishlist** (`CuciMoney+` + `IdeKu`): beli tunai, cicilan bulanan, biaya rutin baru, atau tunda N bulan.
  2. **Proyek / Komitmen Baru** (`IdeKu` + `Daily OS` + `Kronik`): memulai ide baru / mengubah status ke `Proses`, atau menambah beban to-do mingguan.
  3. **Target Produksi Konten** (`KontenKu` + `Daily OS`): menaikkan/menetapkan target tayang mingguan.
  4. **Trade-off Gabungan** (Uang vs Waktu/Energi): skenario yang sekaligus mengubah arus kas (mis. +pemasukan / +pengeluaran) dan beban waktu/tugas mingguan.
- Mendukung **2 pintu masuk (Opsi 3 — Hybrid)**:
  1. **Pintu Chat / Voice / Mode Telepon:** Tool native `stress_test` (+ tag fallback `[STRESS:...]` untuk mode `TEXT_TAGS_ONLY`) dan built-in skill `future-stress-test`.
  2. **Pintu 0-Token di Modul (`CuciMoney+`, `IdeKu`, `KontenKu`):** Tombol *"Uji Dampak"* yang membuka BottomSheet hasil simulasi instan tanpa perlu koneksi LLM, dilengkapi tombol *"Diskusikan di Chat Rem"* untuk handoff ke sesi chat.

### Non-Goals
- Tidak mengubah skema Room Database (`AssistantDatabase` tetap `version = 22`; semua simulasi bersifat *ephemeral* / read-only dan tidak menyimpan tabel skenario baru).
- Tidak membuat halaman layar penuh baru ("Lab Simulasi" terpisah) di navigasi utama atau Apps Hub.
- Tidak mengubah data asli pengguna (saldo, transaksi, status ide, to-do, atau jadwal konten) selama simulasi berlangsung.

### Anti-Goals
- **Jangan biarkan LLM mengarang angka perhitungan.** Semua proyeksi rupiah, persentase budget, pergeseran tanggal wishlist, skor beban tugas, dan rasio mood wajib dihitung oleh `FutureStressTestEngine` di Kotlin.
- **Jangan membocorkan data privat.** Tautan privat `LinkKu` (`isPrivate = true`) dan isi brankas `Hesych` tidak pernah dibaca atau disentuh oleh simulasi.
- **Jangan memaksa pengguna saat data masih minim.** Jika riwayat < 14 hari atau belum ada Master Budget/Kronik, hasil harus jujur menandai keterbatasan data (*low confidence*) alih-alih memberi angka palsu yang meyakinkan.

---

## 3. Constraints

- **Local-First & Zero Mutation:** Seluruh komputasi dijalankan lokal (`Dispatchers.Default`) dari snapshot Room/UIState tanpa request jaringan tambahan dan tanpa menulis ke DAO.
- **Kompatibilitas Tool Calling Ganda:** Wajib berjalan baik pada endpoint OpenAI-compatible dengan `ToolCallMode.AUTO`/`NATIVE_TOOLS` maupun `TEXT_TAGS_ONLY` (`SseTagParser`), mengikuti pola `search_archive` di `RemChatOrchestrator`.
- **Pure-JVM Testability:** `FutureStressTestEngine` hanya boleh memakai kelas Kotlin standar + `java.time.*` (tanpa `android.*` / `Context`), agar selaras dengan konfigurasi unit test `isReturnDefaultValues = true`.
- **Sinkronisasi Dokumentasi:** Setiap perubahan modul, tool, atau skill wajib memperbarui `README.md`.

---

## 4. Approaches Considered & Selected Approach

| Pendekatan | Ringkasan | Trade-off | Status |
| --- | --- | --- | --- |
| **Opsi 1: Chat Tool + Skill saja** | Simulasi hanya bisa dipanggil dari percakapan Rem. | Cepat dibangun dan luwes untuk skenario bebas, tetapi tidak bisa dipakai offline/0-token dari modul tanpa memanggil LLM. | Tidak dipilih |
| **Opsi 2: Layar "Lab Simulasi" Khusus** | Halaman Compose penuh dengan banyak slider dan grafik 30/60/90 hari. | Enak untuk geser angka 0-token, namun menambah kompleksitas navigasi/UI besar dan kaku untuk skenario naratif lintas modul. | Tidak dipilih |
| **Opsi 3 (Dipilih): Hybrid — Pure Engine + Tool Chat + Sheet Modul 0-Token** | Satu `FutureStressTestEngine` deterministik melayani tool chat `stress_test` sekaligus `StressTestPreviewSheet` ringkas di Wishlist (`CuciMoney+`/`IdeKu`), Ide Proyek (`IdeKu`), dan Jadwal (`KontenKu`). | Menggabungkan ketepatan angka lokal + fleksibilitas analisis Rem + akses instan 0-token di modul tanpa membangun halaman Lab besar. | **Dipilih** |

---

## 5. Architecture & Data Model

### 5.1 Lokasi Komponen Baru & Modifikasi
- **Engine Simulasi (Pure Kotlin):**
  - `android/app/src/main/java/com/ecosystemku/assistant/domain/stresstest/FutureStressTestModels.kt`
  - `android/app/src/main/java/com/ecosystemku/assistant/domain/stresstest/FutureStressTestEngine.kt`
- **Pipeline Asisten & Skill:**
  - `data/network/ToolCallingModels.kt` (`RemToolDefinitions`: tambah tool `stress_test`)
  - `data/network/SseTagParser.kt` (tambah `StressTestAction` & tag `[STRESS:...]`)
  - `data/network/ToolCallMapper.kt` (mapping `stress_test` ke `StressTestAction`)
  - `domain/asisten/RemChatOrchestrator.kt` (eksekusi simulasi di putaran tool loop sebagai read-only inspection turn, setara `search_archive`)
  - `android/app/src/main/assets/skills/future-stress-test/SKILL.md` + registrasi di `data/skills/RemSkillRegistry.kt` (`RemSkillSelector.SKILL_STRESS_TEST`)
  - `ui/asisten/AsistenViewModel.kt` + `MainActivity.kt` (tambah `startStressTestHandoffSession(...)` meniru pola `startKontenHandoffSession`)
- **UI 0-Token di Modul:**
  - `ui/components/StressTestPreviewSheet.kt` (komponen BottomSheet bersama)
  - `ui/apps/cucimoney/CuciMoneyScreen.kt` (tombol *"Uji Dampak"* di sheet detail/tab Tabungan Wishlist)
  - `ui/apps/ideku/IdekuScreen.kt` (tombol *"Uji Dampak"* di detail `Idea` maupun `Wishlist`)
  - `ui/apps/kontenku/KontenKuScreen.kt` (tombol *"Uji Target"* di tab `Jadwal` / ringkasan mingguan)

### 5.2 Model Input & Output (`FutureStressTestModels.kt`)

```kotlin
enum class StressHorizon(val days: Int) { DAYS_30(30), DAYS_60(60), DAYS_90(90) }
enum class StressVerdict { AMAN, KUNING, MERAH }

data class StressTestSnapshot(
    val today: LocalDate,
    val currentBookId: Long? = null,
    val books: List<CuciBookEntity>,
    val accounts: List<CuciAccountEntity>,
    val transactions: List<CuciTransactionEntity>,
    val masterBudgets: List<CuciMasterBudgetEntity>,
    val wishlists: List<CuciWishlistEntity>,
    val habits: List<DailyOsHabitEntity>,
    val todos: List<DailyOsTodoEntity>,
    val ideas: List<IdekuIdeaEntity>,
    val kontenItems: List<ContentItemEntity>,
    val kronikEntries: List<KronikEntryEntity>,
    val kgTriples: List<KgTripleSummary> = emptyList()
)

data class StressTestScenario(
    val title: String,
    val horizon: StressHorizon = StressHorizon.DAYS_60,
    val bookNameOrId: String? = null,             // lihat §8 untuk resolusi buku
    val excludeWishlistTitleOrId: String? = null, // mengecualikan wishlist yang sedang diuji dari cek penundaan
    val oneTimeSpendRupiah: Long = 0L,            // mis. beli tunai Rp 4.000.000
    val monthlyCostDeltaRupiah: Long = 0L,        // mis. cicilan/langganan +Rp 500.000/bln
    val monthlyIncomeDeltaRupiah: Long = 0L,      // mis. proyek sampingan +Rp 2.000.000/bln
    val delayStartMonths: Int = 0,                // menggeser jendela simulasi ke bulan ke-N
    val addedActiveProjects: Int = 0,             // mis. +1 proyek Proses di IdeKu
    val addedWeeklyHours: Float = 0f,             // mis. +8 jam/minggu
    val addedWeeklyTodos: Int = 0,                // mis. +4 tugas/minggu di Daily OS
    val targetWeeklyContent: Int? = null          // mis. set target jadi 5 konten/minggu
)

data class DomainImpact(
    val domain: String,       // "Keuangan", "Kapasitas & Habit", "KontenKu", "Energi & Kronik"
    val verdict: StressVerdict,
    val isImpactedByScenario: Boolean,
    val headline: String,
    val metrics: List<String>,
    val risks: List<String>
)

data class StressTestReport(
    val scenarioTitle: String,
    val horizonDays: Int,
    val delayStartMonths: Int,
    val overallVerdict: StressVerdict,
    val confidenceNote: String,   // menandai jika histori < 14 hari / data modul kosong
    val baselineSummary: List<String>,
    val domainImpacts: List<DomainImpact>,
    val dominoEffects: List<String>,
    val alternativesSuggested: List<String>,
    val kgSignals: List<String>
)
```

---

## 6. Aturan Perhitungan Deterministik (`FutureStressTestEngine`)

### 6.1 Baseline 60 Hari Terakhir (`window = [today - 59 days .. today]`)
1. **Keuangan (`CuciMoney+`):**
   - **Buffer Saldo Likuid Net:** Mengikuti aturan `RemPromptBuilder.appendCuciMoneyContext`: ambil akun dalam `book.accountIdsJson` dengan `isSavings == false`, pisahkan akun utang (`type in {"credit", "debt", "hutang"}`). Hitung `liquidAssets = sum(nonDebt.balance)`, `totalDebt = sum(abs(debt.balance))`, dan `netLiquidBuffer = liquidAssets - totalDebt`. Akun investasi (`type == "investment"`) tetap masuk aset kecuali `includeAsset == false` *(Keputusan Penulis Spec)*.
   - **Rata-rata Arus Kas Bulanan:** Hitung total `direction == "in"` dan `direction == "out"` (`transferPair == null`) dalam 60 hari, dibagi `(observedSpanDays.coerceAtLeast(30) / 30.0)` untuk mendapatkan `avgMonthlyIn`, `avgMonthlyOut`, dan `monthlyNet = avgMonthlyIn - avgMonthlyOut`.
   - **Sisa Ruang Master Budget Bulan Ini:** Jika `CuciMasterBudgetEntity` bulan berjalan ada, hitung `budgetRemaining = limitAmount - spentThisMonth`.
   - **Laju Tabungan & Penundaan Wishlist *(Keputusan Penulis Spec)*:** Hitung `baseSavingsRate` bulanan dari rata-rata transaksi `savingsPot != null` dalam 60 hari (atau fallback `0.3 * monthlyNet.coerceAtLeast(0L)` bila belum ada riwayat `savingsPot`). Hitung penundaan pada wishlist aktif non-`Selesai` lain (mengecualikan `excludeWishlistTitleOrId`):
     - Jika `oneTimeSpendRupiah` membuat `buffer` turun di bawah `1 × avgMonthlyOut`, masa pemulihan buffer = `deficit / monthlyNet` (bulan).
     - Jika `monthlyCostDeltaRupiah` mengurangi `monthlyNet`, hitung selisih estimasi waktu penyelesaian wishlist prioritas tertinggi non-target (`remaining / adjustedSavingsRate - remaining / baseSavingsRate`).
2. **Kapasitas & Habit (`Daily OS` + `IdeKu`):**
   - **Habit Completion Rate (30 hari):** Dari `DailyOsHabitEntity` aktif (`!archived`), hitung rata-rata persentase hari terjadwal yang tercentang dalam 30 hari terakhir.
   - **Beban Tugas & Proyek Aktif:** Jumlah `DailyOsTodoEntity` belum selesai (`!done`), jumlah `urgent`/`overdue`, serta jumlah `IdekuIdeaEntity` bertipe `"Idea"` dengan status `"Proses"`.
3. **Produksi Konten (`KontenKu`):**
   - Hitung stok `READY`, `SCRIPTING`, `IDEA`, serta rata-rata draf `PUBLISHED` per minggu dalam 30–60 hari terakhir.
4. **Energi & Mood (`Kronik` + `Otak Digital`):**
   - Hitung proporsi entri non-arsip 60 hari terakhir dengan `moodStatus` termasuk `{"Lelah", "Berat", "Kabur"}` (`lowEnergyRatio`).
   - Cek apakah di hari-hari `lowEnergy` tingkat penyelesaian habit turun (memakai pola serupa `BehavioralSignalExtractor`), dan ambil `kgTriples` dengan relasi `MENURUNKAN`, `BERTENTANGAN`, atau `MENGGANTIKAN` yang relevan.

### 6.2 Pergeseran `delayStartMonths`, Proyeksi Dampak, & Penentuan Zona (`AMAN` / `KUNING` / `MERAH`)

- **Efek `delayStartMonths`:** Jika `delayStartMonths > 0`, jendela simulasi **bergeser maju** ke `[today + delayStartMonths .. today + delayStartMonths + horizon]`. Saldo awal saat keputusan dijalankan menjadi `projectedStartBuffer = netLiquidBuffer + (monthlyNet * delayStartMonths)`, baru setelah itu `oneTimeSpendRupiah` dan `monthlyCostDeltaRupiah` disimulasikan sepanjang penuh `horizon` (30/60/90 hari). *(Ini memastikan opsi `Tunda 2 Bln` benar-benar menguji dampak pasca-pembelian, bukan keluar dari jendela 60 hari.)*

| Domain | Kapan `isImpactedByScenario = true` | Kondisi `MERAH` | Kondisi `KUNING` | Kondisi `AMAN` |
| --- | --- | --- | --- | --- |
| **Keuangan** | `oneTimeSpend != 0 || monthlyCostDelta != 0 || monthlyIncomeDelta != 0` | Proyeksi buffer akhir `horizon` < 0, **atau** `oneTimeSpend` langsung menguras > 85% `liquidAssets`, **atau** `monthlyNet + monthlyIncomeDelta - monthlyCostDelta < 0` saat buffer < 1× pengeluaran bulanan. | Buffer tetap positif tetapi turun di bawah 1× pengeluaran bulanan (`< avgMonthlyOut`), **atau** Master Budget bulan ini tembus > 100%, **atau** estimasi selesainya Wishlist prioritas lain mundur >= 14 hari. | Buffer tetap >= 1× pengeluaran bulanan, Master Budget aman, dan dampak ke jadwal Wishlist < 14 hari. |
| **Kapasitas & Habit** | `addedActiveProjects != 0 || addedWeeklyHours > 0f || addedWeeklyTodos != 0 || targetWeeklyContent != null` | `activeProjects + addedActiveProjects >= 4` sekaligus `habitRate < 60%`, **atau** tambahan beban `effectiveWeeklyHours >= 12f` / `effectiveWeeklyTodos >= 8` saat tugas `overdue/urgent >= 3`. | `activeProjects + addedActiveProjects >= 3` **atau** `effectiveWeeklyHours >= 6f` / `effectiveWeeklyTodos >= 4` saat habit rate 60–79%. | Tambahan beban masih dalam kapasitas tanpa bentrok dengan tunggakan urgent/overdue. |
| **KontenKu** | `targetWeeklyContent != null` | `targetWeeklyContent > 0` dan stok `READY + SCRIPTING` tidak cukup untuk 1 minggu pertama sementara (jika histori publikasi > 0) `target > 2×` kecepatan historis **atau** (jika histori publikasi == 0) `READY + SCRIPTING == 0 && target >= 3` *(Keputusan Penulis Spec)*. | Target di atas kecepatan historis (`> 1.3×`), butuh konversi `IDEA -> SCRIPTING` per minggu; **atau** histori publikasi `0` dengan `target in 1..2` (baseline belum terbentuk). | Stok `READY`/`SCRIPTING` memadai dan target selaras dengan ritme historis. |
| **Energi & Kronik** | Mengikuti keterlibatan beban kerja/konten (`addedActiveProjects > 0 || addedWeeklyHours > 0f || addedWeeklyTodos > 0 || targetWeeklyContent != null`) *(Keputusan Penulis Spec)* | `lowEnergyRatio >= 0.45` **dan** skenario menambah beban kerja/proyek/konten baru (sinyal risiko burnout). | `lowEnergyRatio in 0.25..0.44` **atau** ada sinyal KG `MENURUNKAN`/`BERTENTANGAN` terkait beban/habit aktif. | `lowEnergyRatio < 0.25` atau skenario bersifat meringankan/netral terhadap beban mental. |

- **Coupling Beban `KontenKu` → `Kapasitas & Habit` & `Energi & Kronik`:** Saat `targetWeeklyContent != null`, hitung slot konten minggu berjalan yang **belum** tersinkron ke Daily OS (`syncedThisWeek = count(kontenItems scheduled in current Mon..Sun where dailyOsTodoId != null)`, `netNewSlots = (targetWeeklyContent - syncedThisWeek).coerceAtLeast(0)`). Secara default *(rasio awal, dapat disesuaikan builder)* tiap `1` slot baru menambah `+1` to-do mingguan dan `+1.5f` jam/minggu ke `effectiveWeeklyTodos` dan `effectiveWeeklyHours` apabila `addedWeeklyTodos`/`addedWeeklyHours` tidak diisi manual lebih tinggi.
- **`overallVerdict` *(Keputusan Penulis Spec)*:** Mengambil tingkat terberat (`MERAH` > `KUNING` > `AMAN`) **hanya** dari domain dengan `isImpactedByScenario == true` (domain yang tidak tersentuh skenario tetap ditampilkan sebagai konteks informasi tanpa menaikkan tingkat bahaya secara artifisial).
- **Efek Domino (`dominoEffects`):** Dibangkitkan secara deterministik ketika satu domain menekan domain lain (misalnya: *pengeluaran satu kali menguras buffer → setoran wishlist X tertunda N minggu*, atau *tambahan +10 jam/minggu saat proyek Proses sudah 3 + Kronik 40% Lelah → habit berisiko putus*).
- **Alternatif Otomatis (`alternativesSuggested`):** Khusus skenario finansial yang `KUNING`/`MERAH`, engine otomatis menghitung ulang **2 pembanding cepat**: (a) skenario cicilan 6 bulan (jika sebelumnya tunai), dan (b) skenario `delayStartMonths = 2` (tunda 2 bulan). Untuk skenario proyek/konten yang `KUNING`/`MERAH`, engine menghitung beban jika 1 proyek `Proses` diparkir (`-1`) atau target konten diturunkan 1 slot/minggu.

---

## 7. Entry Points & Alur Pengguna

### 7.1 Pintu 1 — Chat / Voice / Mode Telepon
1. Pengguna bertanya bebas (mis. *"Uji kalau aku beli laptop 12jt cash di buku Personal sekarang dibanding cicil 6 bulan"* atau *"Kalau aku ambil kerjaan sampingan +3jt/bln tapi nyita 10 jam/minggu gimana?"*).
2. `RemSkillSelector` mengenali intent stress test dan memuat skill `future-stress-test` (`SKILL.md`). *(Keputusan Penulis Spec: frasa simulasi what-if seperti `"mampu beli"`, `"worth it"`, `"cicil vs tunai"`, `"tunda beli"` diprioritaskan ke `future-stress-test` dan dikecualikan dari `cucimoney-financial-advisor` agar tidak bentrok dengan aturan lama yang melarang simulasi atau membatasi 2 slot skill.)*
3. **Aturan Multi-Buku di Chat:** Mengikuti `ATURAN PENTING KEUANGAN` di `RemPromptBuilder`, jika skenario melibatkan aspek finansial (`spend`, `monthly_cost`, `monthly_income`) sementara pengguna memiliki > 1 buku di CuciMoney+ dan **belum menyebut nama buku**, Rem **menanyakan bukunya terlebih dahulu** lewat `[CHOICES:single|...]` sebelum menjalankan `stress_test`. Jika hanya ada 1 buku atau skenario murni non-finansial (kapasitas proyek/konten), `stress_test` langsung dijalankan.
4. LLM memanggil tool **`stress_test`** (atau fallback `[STRESS:title=...|book=...|spend=...|monthly_cost=...|monthly_income=...|projects=...|hours=...|todos=...|content_target=...|delay_months=...|horizon=...]`).
5. `RemChatOrchestrator` mengeksekusi `FutureStressTestEngine.evaluate(...)` pada `Dispatchers.Default` (diperlakukan sebagai read-only inspection step yang tidak melanggar `ATURAN IZIN EKSPLISIT` dan tidak memutasikan DB, dengan batas putaran tetap terjaga), lalu mengembalikan hasil terstruktur `StressTestReport` beserta pembanding otomatis ke LLM.
6. Rem menjelaskan dampak hijau/kuning/merah dalam bahasa alami (termasuk Mode Telepon jika aktif) serta dapat menampilkan `[CHOICES:single|...]` untuk menguji variasi skenario lanjutan.

### 7.2 Pintu 2 — Tombol "Uji Dampak" 0-Token di Modul
1. **`CuciMoneyScreen` (Tab Tabungan / Detail Wishlist) & `IdekuScreen` (Detail Wishlist):**
   - Tombol **"Uji Dampak Beli"** langsung membuka `StressTestPreviewSheet` memakai buku aktif `cuciMoneyState.currentBookId` dengan skenario awal `oneTimeSpendRupiah = sisaHargaWishlist` (harga minus tabungan terkumpul) dan `excludeWishlistTitleOrId` diisi item tersebut.
   - Di dalam sheet terdapat **3 chip cepat 0-token** yang langsung menghitung ulang di tempat tanpa LLM: *Beli Tunai*, *Cicil 6 Bln*, *Tunda 2 Bln*.
2. **`IdekuScreen` (Detail Idea bertipe `Idea` status `Belum`/`Parkir`):**
   - Tombol **"Uji Kapasitas"** membuka `StressTestPreviewSheet` dengan `addedActiveProjects = 1` dan pilihan chip cepat estimasi beban waktu (*Ringan +3j/mgg*, *Sedang +7j/mgg*, *Berat +12j/mgg*).
3. **`KontenKuScreen` (Tab Jadwal):**
   - Tombol **"Uji Target"** membuka `StressTestPreviewSheet` dengan stepper target konten/minggu (`1..7`), langsung memproyeksikan kesiapan stok `READY`/`SCRIPTING` sekaligus estimasi beban tambahan ke `Kapasitas & Habit` dan `Energi & Kronik` (dikurangi jadwal minggu berjalan yang sudah sinkron ke Daily OS).
4. **Handoff ke Chat Rem:** Setiap `StressTestPreviewSheet` memiliki 1 tombol **"Diskusikan di Chat Rem"**. Menekan tombol ini menutup overlay modul, berpindah ke `AppTab.ASISTEN`, dan memulai/mengirim ringkasan `StressTestReport` hasil hitungan lokal ke `AsistenViewModel.startStressTestHandoffSession(...)` agar Rem langsung memberi saran strategis tanpa menghitung ulang dari nol.

---

## 8. Edge Cases & Penanganan Data Minim

- **Transaksi < 14 hari atau kosong:** `observedSpanDays` tidak membagi dengan angka terlalu kecil; `confidenceNote` menampilkan peringatan eksplisit *"Histori transaksi CuciMoney+ masih singkat (<14 hari); proyeksi arus kas bersifat estimasi awal."*
- **Tidak ada Master Budget:** Domain Keuangan tetap mengevaluasi `netLiquidBuffer` dan `monthlyNet`, melewati cek persentase Master Budget tanpa error.
- **Tidak ada entri Kronik:** Domain Energi & Kronik melaporkan status `AMAN` dengan catatan *"Belum ada data mood Kronik 60 hari terakhir untuk membaca pola kelelahan."*
- **Multi-buku di CuciMoney+:** Dari UI `CuciMoneyScreen` maupun Wishlist `IdekuScreen`, simulasi otomatis memakai buku aktif (`cuciMoneyState.currentBookId`). Di Chat, jika buku > 1 dan belum disebut pada skenario finansial, Rem menanyakan pilihan buku lewat `[CHOICES:single|...]` terlebih dahulu (tidak pernah menggabungkan angka antar-buku).
- **Skenario sudah defisit di baseline:** Jika `monthlyNet` sudah negatif sebelum skenario ditambahkan, `baselineSummary` langsung menyorot kondisi baseline tersebut agar pengguna tahu risiko bukan semata dari keputusan baru.

---

## 9. Keputusan Desain yang Ditetapkan & Ruang untuk Builder

### Keputusan Desain (Ditetapkan di Spec)
- Seluruh simulasi bersifat **read-only & zero-DB-migration** (`AssistantDatabase` tetap v22).
- Nilai angka mutlak berasal dari `FutureStressTestEngine` (pure Kotlin), bukan LLM.
- Mencakup keempat tipe keputusan sekaligus dengan 2 pintu masuk (Chat Tool/Skill + BottomSheet 0-Token di `CuciMoney+`, `IdeKu`, `KontenKu`).
- Tidak mengubah fungsi `ProactiveEvaluator` atau `BehavioralSignalExtractor` yang sudah ada (cukup memakai tipe data `KgTripleSummary` hasil kueri baca KG).
- **Multi-buku:** Ikuti `currentBookId` di UI (`CuciMoney+` & Wishlist `IdeKu`), dan di Chat wajib tanya buku dulu lewat `[CHOICES:single|...]` jika buku > 1 dan belum disebut.
- **Coupling `KontenKu`:** Target mingguan di `Uji Target` ikut menyumbang beban to-do/jam ke `Kapasitas & Habit` dan `Energi & Kronik` (dikurangi item yang sudah tersinkron ke Daily OS).
- *(Keputusan Penulis Spec untuk detail minor):* Pergeseran jendela `delayStartMonths`, definisi `netLiquidBuffer` (`assets - debts`, `isSavings == false`), penyaringan `overallVerdict` hanya dari domain terdampak, formula penundaan wishlist, fallback 0-history `KontenKu`, dan prioritas skill `future-stress-test` di atas `cucimoney-financial-advisor`.

### Diserahkan ke Builder
- Penataan visual detail di `StressTestPreviewSheet` (warna badge/kartu mengikuti token `SemanticSuccess`, `SemanticWarning`, `SemanticDanger`, `AppCuciMoney`, `AppIdeKu`, `AppKontenKu` di `ui/theme/`).
- Format serialisasi ringkas laporan teks dari `FutureStressTestEngine` ke LLM agar hemat token sekaligus mudah dibaca.
- Penentuan daftar keyword pemicu lengkap di `assets/skills/future-stress-test/SKILL.md` dan `RemSkillSelector` (tetap menjaga `negativeTriggers` agar pertanyaan pengeluaran masa lalu biasa tidak salah memicu skill ini).
- Struktur kasus uji pada `FutureStressTestEngineTest`, `ToolCallMapperStressTest`, dan `SseTagParserStressTest`.
