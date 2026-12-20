# Desain Jadwal Otomatis Panggung Rem (Wallpaper & Kostum 4 Slot)

- **Tanggal:** 2026-12-20
- **Status:** Menunggu review & persetujuan user
- **Ukuran:** Perubahan kecil–menengah (tidak menyentuh skema Room DB `v22`, tidak menambah dependency, tidak memakai `AlarmManager` / service latar belakang)
- **Konteks Roadmap:** Tahap 1 & 2 dari 4 fitur suasana yang direncanakan (1. Jadwal Wallpaper, 2. Jadwal Kostum/Model, 3. Partikel Stage, 4. Ambient Sound Mixer ala *A Soft Murmur*). Tahap 3 & 4 akan dirancang terpisah setelah tahap ini selesai.

---

## 1. Tujuan & Alasan

Aplikasi saat ini sudah mendukung wallpaper kustom (namun hanya 1 slot) serta banyak kostum Live2D (2 bawaan: `maid`, `swimsuit` + kostum kustom hasil impor ZIP melalui `CostumeStore`). Agar panggung Rem terasa lebih hidup mengikuti ritme harian tanpa harus diganti manual terus, user ingin:
- Wallpaper berganti otomatis pada jam tertentu.
- Kostum/model Rem (termasuk **kostum tambahan hasil impor ZIP**) berganti otomatis pada jam tertentu.
- Masing-masing fitur punya sakelar **Aktif / Nonaktif** sendiri di Setelan.

---

## 2. Goals, Non-Goals, & Anti-Goals

### Goals
1. **Jadwal 4 slot tetap (`Pagi`, `Siang`, `Sore`, `Malam`)** dengan jam mulai default yang dapat diedit user:
   - `Pagi`: `05:00`
   - `Siang`: `11:00`
   - `Sore`: `15:00`
   - `Malam`: `18:30`
2. **Toggle terpisah:** `Ganti Wallpaper Otomatis` dan `Ganti Kostum Otomatis` dapat diaktifkan atau dimatikan secara independen di **Setelan → Tampilan**.
3. **Mendukung semua kostum impor:** Pilihan kostum di setiap slot bersumber langsung dari `availableCostumes` (`CostumeStore.listCostumeOptions()`), sehingga kostum bawaan (`maid`, `swimsuit`) maupun kostum kustom ZIP otomatis tersedia.
4. **Multi-slot wallpaper tanpa saling menghapus:** Gambar wallpaper per slot disimpan di `filesDir/stage_wallpaper/` dengan nama unik per slot sehingga tidak menghapus file milik slot lain maupun wallpaper manual.
5. **Override manual tetap dihormati:** Jika user mengganti wallpaper/kostum secara manual atau baru mengimpor kostum baru saat jadwal aktif, pilihan tersebut bertahan sampai batas slot waktu berikutnya tiba.
6. **Aman saat percakapan aktif:** Pergantian model Live2D ditunda sementara apabila Rem sedang berbicara (`isSpeaking` / TTS aktif) atau sedang berada di Mode Telepon (`isCallModeActive`), lalu diterapkan begitu selesai.

### Non-Goals
- Menambah daftar jadwal bebas (jumlah aturan dinamis di luar 4 slot).
- Efek partikel (hujan, salju, bunga) dan suara alam / Ambient Mixer (masuk tahap 3 & 4).
- Mengubah nilai `Redupkan Background` (`dimAlpha`) menjadi per-slot; tetap memakai slider global `asisten_wallpaper_dim` yang sudah ada.
- Menyertakan wallpaper jadwal ke dalam Backup ZIP v3 / Google Drive Cloud Backup pada tahap ini.
- Memakai `AlarmManager` atau `WorkManager` latar belakang.

### Anti-Goals
- **Menimpa balik pilihan manual:** User memilih kostum/wallpaper manual atau baru mengimpor kostum baru, lalu langsung diganti balik saat kembali ke tab Asisten.
- **Layar blank / error saat kostum terhapus:** Slot yang menunjuk ke `costumeId` yang sudah dihapus atau tidak ada setelah restore harus otomatis fallback aman ke `maid`.
- **Memutus audio / WebGL crash:** Mengganti model Live2D tepat saat TTS/Mode Telepon berlangsung.
- **Menghapus wallpaper slot lain:** Mempertahankan perilaku lama `stage_wallpaper.listFiles().forEach { it.delete() }` yang akan menghilangkan gambar slot lain.

---

## 3. Batasan (Constraints)

- **Stack & Pola Eksisting:** Kotlin + Jetpack Compose + `SharedPreferences` (`asisten_prefs`) + `kotlinx.serialization` + `WebViewAssetLoader` (`/wallpaper/` dan `/costumes/`).
- **Tanpa Migrasi DB:** `AssistantDatabase` tetap di `version = 22`.
- **Komponen UI Eksisting:** Pemilih jam memakai `RemTimePickerDialog` (`ui/components/RemPickers.kt`).
- **Lifecycle:** `MainActivity.kt` sudah memanggil `asistenViewModel.setForegroundActive(true/false)` pada `ON_START` / `ON_STOP`.
- **Integrasi `CostumeStore`:** URL kostum kustom wajib memakai `CostumeOption.versionedModelUrl()` (`?v=<importedAtMs>`) agar WebView tidak memakai tekstur lama dari cache; `stage.js` sudah aman untuk gonta-ganti kostum yang berbagi `baseTexture` (`destroyModelSafely`).

---

## 4. Pendekatan yang Dipertimbangkan (Approaches)

1. **`SharedPreferences` JSON + Resolver Murni Kotlin + Pengecekan Foreground *(Dipilih)***
   - Menyimpan konfigurasi 4 slot sebagai JSON di `asisten_prefs`.
   - Logika pemilihan slot aktif & pengecekan override ditempatkan di kelas/fungsi murni (`live2d/StageScheduleModels.kt` & `live2d/StageScheduleResolver.kt`) sehingga mudah di-unit-test JVM.
   - Evaluasi jadwal dijalankan di `AsistenViewModel` saat `ON_START`, masuk tab Asisten, saat jadwal/slot diubah, saat TTS/Mode Telepon selesai, serta ticker coroutine ringan tiap 60 detik *hanya* ketika app foreground dan minimal satu toggle jadwal aktif.
   - UI diletakkan di file baru `ui/setelan/SetelanStageScheduleSection.kt` agar `SetelanScreen.kt` tidak makin besar.
   - *Trade-off:* paling ringan, nol beban baterai latar belakang, nol risiko migrasi DB; wallpaper slot belum ikut backup otomatis pada tahap ini.

2. **Tabel Baru Room DB (`v23`) + `AlarmManager` / `WorkManager`**
   - *Alasan ditolak:* terlalu kompleks untuk fitur visual yang hanya terlihat saat aplikasi dibuka, menambah risiko migrasi schema dan beban alarm sistem.

3. **Logika Jadwal di `stage.js` (WebView)**
   - *Alasan ditolak:* memecah *single source of truth*, state UI Compose bisa tidak sinkron dengan WebView, sulit diuji JVM, dan rawan error saat kostum kustom dihapus.

---

## 5. Rincian Desain

### A. Model Data (`live2d/StageScheduleModels.kt`)
- Enum `StageTimeSlot(val id: String, val label: String, val defaultHour: Int, val defaultMinute: Int)`:
  - `MORNING("morning", "Pagi", 5, 0)`
  - `NOON("noon", "Siang", 11, 0)`
  - `AFTERNOON("afternoon", "Sore", 15, 0)`
  - `NIGHT("night", "Malam", 18, 30)`
- `@Serializable data class StageScheduleSlotConfig`:
  - `slotId: String`
  - `startMinuteOfDay: Int` (range `0..1439`)
  - `wallpaperFile: String? = null` (nama file relatif di `filesDir/stage_wallpaper/`, `null` = pakai wallpaper manual/default)
  - `costumeId: String? = null` (`null` = pakai kostum manual/default; dapat berisi `"maid"`, `"swimsuit"`, atau ID kostum kustom dari `CostumeStore`)
- `@Serializable data class StageScheduleConfig`:
  - `wallpaperScheduleEnabled: Boolean = false`
  - `costumeScheduleEnabled: Boolean = false`
  - `slots: List<StageScheduleSlotConfig>` (selalu dinormalisasi tepat 4 slot unik sesuai `StageTimeSlot.entries`)
- Konstanta pref di `asisten_prefs`:
  - `asisten_stage_schedule_json` (JSON `StageScheduleConfig`)
  - `asisten_stage_schedule_wp_last_key` (format `"YYYY-MM-DD|<slotId>"`)
  - `asisten_stage_schedule_costume_last_key` (format `"YYYY-MM-DD|<slotId>"`)

### B. Resolusi Jadwal (`live2d/StageScheduleResolver.kt`)
- `resolveActiveSlot(nowMinuteOfDay: Int, slots: List<StageScheduleSlotConfig>): StageTimeSlot`
  - Mengurutkan slot berdasarkan `startMinuteOfDay` menaik.
  - Slot aktif adalah slot dengan `startMinuteOfDay <= nowMinuteOfDay` paling besar.
  - Jika `nowMinuteOfDay` lebih kecil dari slot paling awal di hari itu (mis. pukul `02:00` saat slot paling awal `05:00`), maka slot aktif adalah slot dengan `startMinuteOfDay` paling akhir (wrap-around ke slot `Malam` hari sebelumnya).
  - Untuk perhitungan key override `"YYYY-MM-DD|<slotId>"`, kondisi wrap-around tetap menggunakan **tanggal siklus slot** (`nowDate.minusDays(1)`) sehingga pergantian melewati tengah malam (`23:59 → 00:00`) tidak dianggap sebagai slot baru yang menimpa override manual.
- `shouldApplyScheduledChange(...)`:
  - Mengembalikan apakah perubahan perlu diterapkan untuk kategori Wallpaper atau Kostum berdasarkan: `enabled`, `currentSlotKey != lastAppliedKey`, dan keberadaan nilai pada slot (`null` → fallback ke nilai manual/default saat ini).
- `sanitizeDeletedCostume(config: StageScheduleConfig, deletedId: String): StageScheduleConfig`
  - Mengubah `costumeId` yang cocok dengan `deletedId` menjadi `null` (atau fallback UI `"maid"`), agar jadwal tetap bersih.
- `resolveEffectiveCostumeId(slotCostumeId: String?, manualCostumeId: String, availableIds: Set<String>): String`
  - Jika `slotCostumeId` valid di `availableIds`, pakai itu; jika tidak ada di `availableIds` atau `null`, fallback ke `manualCostumeId` (jika valid), atau `"maid"`.

### C. Penyimpanan Wallpaper Multi-Slot (`AsistenViewModel.kt`)
- File wallpaper manual tetap disimpan lewat kunci `asisten_wallpaper_file` dengan nama `manual_<ts>.jpg` (tetap kompatibel dengan file lama yang sudah tersimpan).
- File wallpaper slot disimpan sebagai `slot_<slotId>_<ts>.jpg` di `filesDir/stage_wallpaper/`.
- Saat mengganti atau mereset wallpaper **manual**: hanya hapus file yang **tidak** dirujuk oleh slot jadwal mana pun (hindari `listFiles().forEach { it.delete() }`).
- Saat mengganti atau menghapus wallpaper **satu slot**: hanya hapus file lama milik slot tersebut jika tidak dipakai slot lain atau `asisten_wallpaper_file`.
- Helper pembersihan aman (`cleanupUnusedWallpaperFiles`) dapat dipanggil setelah perubahan wallpaper manual/slot selesai.

### D. Integrasi dengan `AsistenViewModel` & `CostumeStore`
- Tambah field di `AsistenUiState`: `stageSchedule: StageScheduleConfig` dan `activeScheduleSlotId: String?` (untuk penanda visual `"Aktif"` di UI Setelan).
- **Kapan jadwal dievaluasi (`evaluateStageSchedule()`):**
  1. Saat inisialisasi / `refreshAsistenPrefsIntoState()`.
  2. Saat `setForegroundActive(true)` (`ON_START`) dan saat pindah ke tab Asisten.
  3. Saat toggle jadwal dihidupkan atau jam/isi slot diubah (langsung mereset `lastAppliedKey` terkait agar efek langsung terasa).
  4. Melalui coroutine loop ringan tiap 60 detik hanya saat `isForeground && (wallpaperScheduleEnabled || costumeScheduleEnabled)`.
  5. Saat TTS / ucapan Rem selesai atau Mode Telepon berakhir, jika ada pergantian kostum yang tadi tertunda (`pendingScheduledCostumeSlotKey`).
- **Tunda pergantian kostum saat bicara/telepon:**
  - Wallpaper boleh langsung berganti halus (`StageAPI.setBackground`).
  - Jika `isCallModeActive` atau `audioManager.isSpeaking()` (atau sedang streaming jawaban AI aktif), pergantian kostum ditunda dan dicatat sebagai pending, lalu dieksekusi segera setelah kondisi aman.
- **Override manual & impor kostum baru:**
  - Saat user memanggil `setStageWallpaper` / `clearStageWallpaper`: tulis `asisten_stage_schedule_wp_last_key = currentCycleSlotKey` (jika jadwal wallpaper aktif).
  - Saat user memanggil `setRemCostume` atau `importCostumeZip` berhasil: tulis `asisten_stage_schedule_costume_last_key = currentCycleSlotKey` (jika jadwal kostum aktif), sehingga pilihan manual / kostum baru langsung dipakai sampai batas slot berikutnya.
- **Rename & hapus kostum impor:**
  - Rename hanya mengubah `displayName` sementara jadwal menyimpan `id`, sehingga otomatis tetap sinkron.
  - `deleteCostume(id)` memanggil `sanitizeDeletedCostume(stageSchedule, id)` dan menyimpan JSON terbaru agar tidak meninggalkan referensi `id` mati.
- **Restore backup / `reloadCostumes`:**
  - Resolver selalu memvalidasi `costumeId` terhadap `availableCostumes`; bila kostum belum/tidak tersedia di perangkat tujuan, otomatis fallback ke kostum bawaan (`maid`) tanpa crash.
- **Penting:** Pergantian kostum oleh jadwal **tidak** menimpa `PREF_ACTIVE_COSTUME` manual user (kecuali tidak ada fallback valid), sedangkan tampilan `remCostume` & stage mencerminkan kostum efektif saat ini. *Catatan builder:* agar konsisten dengan perilaku `AsistenViewModel.setRemCostume`, pastikan pemanggilan internal `applyScheduledCostume(...)` tidak menampilkan toast/banner mengganggu saat perpindahan otomatis terjadi di awal buka app.

### E. UI Setelan (`ui/setelan/SetelanStageScheduleSection.kt`)
Diletakkan di dalam kartu **Tampilan** di `SetelanScreen.kt`, tepat di bawah pengaturan Wallpaper & Kostum manual:
- Header **`Jadwal Otomatis Panggung`** dengan 2 baris switch:
  - `Ganti Wallpaper Otomatis`
  - `Ganti Kostum Otomatis`
- Saat **kedua** switch OFF: daftar 4 slot dilipat agar halaman Setelan tetap ringkas.
- Saat **minimal satu** switch ON: tampil 4 baris slot (`Pagi`, `Siang`, `Sore`, `Malam`):
  - Badge kecil `Aktif` pada slot yang sedang berjalan sesuai jam sekarang.
  - Jam mulai (klik membuka `RemTimePickerDialog` yang sudah ada).
  - Thumbnail wallpaper (muncul/aktif jika switch Wallpaper ON; klik untuk pilih gambar via picker, ikon hapus kecil untuk mengosongkan kembali ke default).
  - Pemilih kostum dropdown/dialog (muncul/aktif jika switch Kostum ON; menampilkan opsi **"Default (Manual)"**, `Maid`, `Swimsuit`, serta seluruh **kostum kustom hasil impor**).
- Tetap mengikuti token warna & tipografi eksisting (`UiSans`, `AccentBlue`, `ElevatedSurface`, `BorderSubtle`, `TextPrimary`, `TextMuted`).

---

## 6. Yang Diserahkan ke Implementer (Left to the Builder)

- Detail layout dropdown/dialog pemilih kostum per slot di `SetelanStageScheduleSection.kt` (mis. `DropdownMenu` atau `Dialog` list kompak memakai `availableCostumes`).
- Penanganan gambar picker mana slot yang sedang dipilih (`pendingWallpaperSlotId` di composable Setelan saat `ActivityResultLauncher` mengembalikan `Uri`).
- Pembersihan/komposisi coroutine ticker 60 detik di `AsistenViewModel` (mengikuti pattern `viewModelScope` yang sudah ada).
- Nama & struktur unit test JVM di `android/app/src/test/...` untuk `StageScheduleResolver` (wrap-around tengah malam, jam custom acak tidak urut, slot kosong fallback, override manual, sanitasi hapus kostum).
