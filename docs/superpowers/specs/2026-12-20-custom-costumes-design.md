# Desain Fitur Kostum Kustom Live2D (Impor ZIP & Backup)

- **Tanggal:** 2026-12-20
- **Status:** Siap direview & disetujui user (builder check selesai)
- **Ukuran:** Project (menyentuh penyimpanan lokal, impor/validasi ZIP, generator `Character.model3.json`, `WebViewAssetLoader`, `stage.js`, `Live2DStageController`, `AsistenViewModel`, UI `Setelan`, `EcosystemBackupRepository`, dan `CloudBackupWorker`)

---

## 1. Tujuan & Latar Belakang

User membuat banyak kostum baru untuk Rem menggunakan **Rem Costume Studio** (`com.ecosystemku.costumestudio`), yang mengekspor paket `.zip` berisi `Character.moc3` (Cubism 4.2 `V4_02`), `Character.physics3.json`, `textures/texture_00.png` (base asli), `textures/texture_01.png` dst. (atlas kostum baru), `motions/*.motion3.json`, dan `Character.model3.json`.

Saat ini Rem-assistant hanya mendukung 2 kostum yang di-*hardcode* (`maid` dan `swimsuit`) di empat tempat:
- `android/app/src/main/assets/live2d/stage.js` (`COSTUME_MODELS`, `normalizeCostume`)
- `android/app/src/main/java/com/ecosystemku/assistant/live2d/Live2DStageController.kt` (`setCostume`, `WebViewAssetLoader`)
- `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt` (init & `setRemCostume`)
- `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt` (baris 2 `SegmentedPillButton`)

Fitur ini memungkinkan user mengimpor kostum baru langsung dari file `.zip` hasil ekspor **Rem Costume Studio** di dalam aplikasi tanpa *rebuild* APK, mengelolanya (pilih, ganti nama, hapus), dan menyertakannya ke dalam backup ekosistem ZIP v3 dengan aman.

---

## 2. Goals, Non-Goals, dan Anti-Goals

### Goals
1. **Impor ZIP langsung di aplikasi:** User dapat memilih `.zip` ekspor Rem Costume Studio lewat Storage Access Framework (`OpenDocument`) dan langsung memakainya sebagai kostum Rem tanpa *rebuild* APK.
2. **Kompatibilitas penuh dengan animasi & parameter aplikasi:** Semua kostum hasil impor tetap memakai grup `Motions` dan `Groups` (`EyeBlink`, `LipSync`) bawaan dari `assets/live2d/characters/rem/Character.model3.json` sehingga ekspresi, kedip, lipsync, `wave`, `explain`, `thinking`, dan motion kustom Rem-assistant tetap berjalan.
3. **Multi-texture & hemat penyimpanan:** Mendukung 1 atau banyak halaman atlas kostum (`texture_01.png`, `texture_02.png`, dst.) serta otomatis memakai ulang `texture_00.png` dan `Character.physics3.json` bawaan `rem_swimsuit` (atau `rem`) bila hash SHA-256 cocok — menghemat ~1,5 MB per kostum.
4. **Manajemen koleksi kostum:** Tampilan daftar/chip yang mendukung banyak kostum, dengan aksi **pilih**, **ganti nama**, dan **hapus** khusus kostum impor (`maid` & `swimsuit` tetap terkunci sebagai kostum bawaan).
5. **Backup & restore terintegrasi yang aman untuk Cloud Backup:** Kostum impor ikut ke dalam format backup ekosistem ZIP v3 (`assistant/costumes/` + `costumes_meta.json`) dengan *switch* **"Sertakan Kostum"** agar `CloudBackupWorker` tidak otomatis membengkak atau OOM saat koleksi kostum sudah banyak.

### Non-Goals
- Mengedit posisi, mesh, atau membuat kostum di dalam Rem-assistant (tetap dikerjakan di Rem Costume Studio).
- Mendukung model Live2D dari karakter lain dengan nama parameter/rig yang berbeda dari Rem.
- Mengubah atau menghapus kostum bawaan (`maid`, `swimsuit`).
- Menambahkan cloud sync/streaming terpisah atau chunked upload Google Drive baru.
- Mengunduh katalog kostum dari server/internet.

### Anti-Goals (Gagal Secara Desain Meski Teknis Berjalan)
- **Motion rusak / pose beku:** Memakai mentah-mentah `Character.model3.json` dari ZIP ekspor Rem Costume Studio (yang menaruh semua motion di grup kosong `""` dan tidak memiliki `00_Wave_01`, `00_Explain_01`, dll.).
- **Kostum terhapus diam-diam saat restore backup lama:** Restore mode `replaceAll` dari ZIP backup yang dibuat **tanpa** `costumes_meta.json` / `assistant/costumes/` (backup lama atau backup dengan *switch* kostum nonaktif) tidak boleh menghapus koleksi kostum lokal user.
- **Auto-backup cloud OOM:** Menyertakan puluhan MB file kostum ke `CloudBackupWorker` secara default tanpa *opt-in* user.
- **Path traversal / Zip-Slip:** Menerima entry ZIP dengan `..` atau menulis di luar `filesDir/costumes/<id>/`.
- **Crash/blank stage saat kostum aktif rusak atau hilang:** Aplikasi harus otomatis fallback ke `maid` bila kostum terpilih tidak ada di disk atau gagal dimuat di WebGL.

---

## 3. Kendala & Temuan Teknis Terverifikasi

1. **Basis file hasil ekspor Rem Costume Studio (`rem_baju_tidur_costume.zip`, `rem_wedding_dress_costume.zip`):**
   - `textures/texture_00.png` (1.553.475 byte, SHA-256 `62b1614017eee471612228c922967c54d12086d0740a8c80f8a2b8b29723c3a9`) dan `Character.physics3.json` (17.357 byte, SHA-256 `d8e969dfd47f35e16a34993bc8fd324328fef0554cf82db3d739b8069a99d40d`) **identik byte-per-byte** dengan `android/app/src/main/assets/live2d/characters/rem_swimsuit/`.
   - `textures/texture_01.png` berukuran ~0,7–1,9 MB dan `Character.moc3` ~1,5–1,6 MB. Total tambahan per kostum setelah deduplikasi hanya ~2,2–3,5 MB.
   - `Character.model3.json` dari tool meletakkan semua motion di `FileReferences.Motions[""]` tanpa grup bernama (`idle`, `happy`, `wave`, dst.).
2. **Konvensi `WebViewAssetLoader`:**
   - Saat ini `Live2DStageController` memetakan `/assets/` → `AssetsPathHandler(context)` dan `/wallpaper/` → `InternalStoragePathHandler(context, wallpaperDir)`.
   - Origin aman: `https://appassets.androidplatform.net`. `allowFileAccess` dan `allowContentAccess` tetap `false`.
3. **Konvensi Backup Ekosistem ZIP v3:**
   - `EcosystemBackupRepository.kt` memakai `ZipOutputStream` / `ZipInputStream` dan memiliki pola file-backed module di `SkillBackupCodec.kt` (`assistant/skills/` + `skills_meta.json`).
   - `buildEcosystemZipBytes()` mengembalikan `ByteArray` di RAM, dan `CloudBackupWorker.kt` menggunakannya (plus opsional `CloudBackupCrypto.encrypt(zipBytes, passphrase)` di RAM).

---

## 4. Pendekatan yang Dipertimbangkan (Approaches)

### Strategi Penyimpanan & Distribusi Kostum
| Opsi | Ringkasan | Trade-off | Keputusan |
| :--- | :--- | :--- | :--- |
| **Opsi A — Impor ZIP di Aplikasi** | Simpan di `filesDir/costumes/<id>/`, sajikan via `/costumes/` | Tanpa rebuild APK, APK tetap ringan (~2,2–3,5 MB per kostum di storage). Perlu alur impor/hapus & backup. | **Dipilih** |
| Opsi B — Bundel Statis di APK | Taruh semua kostum di `assets/live2d/characters/` | Tanpa UI impor/hapus, tapi setiap kostum baru wajib rebuild APK & ukuran APK membengkak. | Ditolak |
| Opsi C — Hybrid | Bundel `baju_tidur` & `wedding_dress` + impor ZIP | APK awal +~5,5 MB tanpa kebutuhan mendesak karena Opsi A sudah mencakup impor keduanya. | Ditolak |

### Strategi Backup Kostum
| Opsi | Ringkasan | Trade-off | Keputusan |
| :--- | :--- | :--- | :--- |
| **Opsi 1 — Ikut ZIP Ekosistem v3 + Switch "Sertakan Kostum"** | Pakai `assistant/costumes/` & `costumes_meta.json` (pola `SkillBackupCodec`), dengan toggle lokal ZIP terpisah dari toggle Cloud Backup (satu toggle yang mencakup upload cloud manual maupun auto-backup terjadwal) | 1 file backup utuh & konsisten dengan arsitektur existing; cloud backup tetap ringan secara default karena opt-in. | **Dipilih** |
| Opsi 2 — Paket Backup Kostum Terpisah | File `costumes_backup.zip` khusus kostum saja | Sangat hemat RAM, tapi user harus mengelola 2 file backup saat pindah HP. | Ditolak |
| Opsi 3 — Keduanya | Backup ekosistem + backup kostum terpisah | Paling lengkap tapi menambah kompleksitas UI & kode yang belum diperlukan. | Ditolak |

---

## 5. Rancangan Detail

### 5.1 Model Data & Penyimpanan (`CostumeStore`)
Buat komponen baru di package `com.ecosystemku.assistant.live2d` (atau `data/costumes/` — pilihan implementasi builder):

- **Direktori akar:** `File(context.filesDir, "costumes")`
- **Struktur per kostum:**
  ```text
  filesDir/costumes/
    index.json
    <costumeId>/
      Character.moc3
      Character.model3.json       # digenerate ulang oleh aplikasi
      textures/
        texture_01.png            # (dan texture_02.png dst. jika ada)
        texture_00.png            # hanya ada jika hash != rem_swimsuit dan != rem
      Character.physics3.json     # hanya ada jika hash != rem_swimsuit dan != rem
  ```
- **Skema `index.json` (`CostumeIndexDto`, `@Serializable`):**
  ```kotlin
  @Serializable
  data class CustomCostumeRecord(
      val id: String,              // slug unik aman: huruf kecil, angka, '_' (tidak boleh "maid" atau "swimsuit")
      val displayName: String,     // nama tampil untuk user, mis. "Baju Tidur"
      val importedAtMs: Long,
      val sizeBytes: Long,         // total ukuran file di folder <id>/
      val textureCount: Int,       // jumlah total texture yang direferensikan model3.json
      val baseTextureSource: String, // "rem_swimsuit" | "rem" | "local"
      val physicsSource: String      // "rem_swimsuit" | "rem" | "local"
  )
  ```
- **Model UI gabungan (`CostumeOption`):**
  - Built-in selalu ada di awal daftar:
    - `id = "maid"`, `displayName = "Maid"`, `isBuiltIn = true`, `modelUrl = "./characters/rem/Character.model3.json"`
    - `id = "swimsuit"`, `displayName = "Swimsuit"`, `isBuiltIn = true`, `modelUrl = "./characters/rem_swimsuit/Character.model3.json"`
  - Custom diurutkan berdasarkan `importedAtMs` (terbaru/terlama konsisten):
    - `id = record.id`, `displayName = record.displayName`, `isBuiltIn = false`, `modelUrl = "/costumes/${record.id}/Character.model3.json"`

### 5.2 Pipeline Impor ZIP & Generator `Character.model3.json`
Alur `importCostumeZip(uri/inputStream, suggestedName)`:
1. **Validasi & Ekstraksi Aman (Anti Zip-Slip):**
   - Normalkan `\` → `/` dan tolak entry yang mengandung `..` atau path absolut yang lolos keluar folder temp `canonicalTarget`.
   - Mendukung ZIP yang dibungkus subfolder (cari direktori yang berisi pasangan `*.model3.json` dan `*.moc3`, kedalaman maks 3 level — serupa konvensi Rem Costume Studio).
   - Batas keamanan ukuran dekompresi per kostum (mis. maks 100 MB total / 25 MB per file) untuk mencegah zip bomb.
   - Wajib memiliki file `.moc3` dan minimal 1 file tekstur di daftar `FileReferences.Textures` (atau fallback pencarian `textures/texture_*.png`).
2. **Penentuan Nama & ID Unik:**
   - Default `displayName` diturunkan dari nama file ZIP (hapus ekstensi `.zip`, suffix `_costume`/`costume`, awalan `rem_`, ganti `_`/`-` jadi spasi, Title Case; contoh: `rem_baju_tidur_costume.zip` → `"Baju Tidur"`).
   - `id` dislugifikasi aman (`[a-z0-9_]+`, maks 40 karakter); bila bentrok dengan `"maid"`, `"swimsuit"`, atau ID yang sudah ada, tambahkan suffix `_2`, `_3`, dst.
3. **Deduplikasi SHA-256 terhadap Aset Bawaan:**
   - Hitung SHA-256 `assets/live2d/characters/rem_swimsuit/textures/texture_00.png` dan `assets/live2d/characters/rem/textures/texture_00.png` (dan masing-masing `Character.physics3.json`).
   - Untuk tiap file tekstur yang direferensikan `FileReferences.Textures`:
     - Jika hash cocok dengan `rem_swimsuit/textures/texture_00.png` → referensikan `../../assets/live2d/characters/rem_swimsuit/textures/texture_00.png` (tidak disalin).
     - Else jika cocok dengan `rem/textures/texture_00.png` → referensikan `../../assets/live2d/characters/rem/textures/texture_00.png`.
     - Else → salin ke `<costumeId>/textures/<safeFileName>` dan referensikan `textures/<safeFileName>`.
   - Perlakuan sama untuk `FileReferences.Physics`:
     - Jika cocok dengan `rem_swimsuit` / `rem` → referensikan `../../assets/live2d/characters/<base>/Character.physics3.json`.
     - Else → salin ke `<costumeId>/Character.physics3.json` dan referensikan `Character.physics3.json`.
   - `Character.moc3` selalu disalin ke `<costumeId>/Character.moc3`.
   - Seluruh `motions/*.motion3.json` dari ZIP diabaikan.
4. **Generasi `Character.model3.json`:**
   - Baca template `Motions` dan `Groups` langsung dari `assets/live2d/characters/rem/Character.model3.json`.
   - Tulis ulang setiap path `File` di `Motions` menjadi `../../assets/live2d/characters/rem/<originalFile>` sehingga resolusi URL terhadap `https://appassets.androidplatform.net/costumes/<id>/Character.model3.json` menghasilkan `https://appassets.androidplatform.net/assets/live2d/characters/rem/motions/...`.
   - Tulis `Version: 3`, `FileReferences.Moc: "Character.moc3"`, `FileReferences.Textures: [...]`, `FileReferences.Physics: "..."` (jika ada), `FileReferences.Motions: {...}`, dan `Groups: [...]`.
5. **Commit Atomik:**
   - Ekstrak & tulis ke folder sementara `costumes/.tmp_<uuid>/`, lalu `renameTo` ke `costumes/<id>/` dan perbarui `index.json`. Jika gagal di tengah jalan, bersihkan folder sementara tanpa merusak kostum yang sudah ada.
6. **Validasi Runtime & Hapus/Rename:**
   - `renameCostume(id, newName)`: hanya mengubah `displayName` di `index.json` (trim, non-kosong, maks 40 karakter). `id` dan folder tidak berubah agar preferensi aktif dan backup tetap stabil.
   - `deleteCostume(id)`: menolak `"maid"`/`"swimsuit"`, hapus folder `<id>/`, hapus dari `index.json`. Jika kostum yang dihapus sedang aktif, otomatis pindah ke `"maid"`.
   - **Perilaku saat Reset Data (diputuskan user):** Baik `resetAssistantData()` maupun `resetAllEcosystemData()` **mempertahankan** `filesDir/costumes/` dan preferensi `asisten_rem_costume` (mengikuti preseden `stage_wallpaper`), tidak ikut menghapus kostum impor. Penghapusan kostum hanya dilakukan secara eksplisit lewat menu **Kelola**.

### 5.3 Integrasi WebView & Stage Live2D
1. **`Live2DStageController.kt`:**
   - Tambah `val costumesDir = File(context.filesDir, "costumes").apply { mkdirs() }` dan daftarkan `.addPathHandler("/costumes/", WebViewAssetLoader.InternalStoragePathHandler(context, costumesDir))` pada `WebViewAssetLoader`.
   - Ubah `setCostume(costume: String)` → `setCostume(costumeId: String, modelUrl: String?)` (atau tetap simpan `pendingCostumeId` + `pendingModelUrl` dengan default `"maid"` & `"./characters/rem/Character.model3.json"`).
   - Saat memuat `stage.html`, kirim query param `?costume=<id>` dan bila custom kirim `&modelUrl=<encoded>`. Di `onPageFinished`, panggil `window.StageAPI?.setCostume?.(<id>, <modelUrlOrNull>)`.
   - **Penting:** Untuk URL custom `/costumes/<id>/Character.model3.json`, pastikan URL yang diteruskan adalah path/URL same-origin yang valid di `WebViewAssetLoader` (mis. `https://appassets.androidplatform.net/costumes/<id>/Character.model3.json` atau relatif `../../costumes/<id>/Character.model3.json` — builder memverifikasi perilaku `cubism4.min.js` saat memuat file JSON tersebut di WebView).
2. **`stage.js`:**
   - Pertahankan `COSTUME_MODELS` untuk built-in (`maid`, `swimsuit`).
   - Ubah `setCostume(name, modelUrl)` agar menerima `modelUrl` opsional dari host:
     - Jika `name` ada di `COSTUME_MODELS`, pakai path built-in.
     - Else jika `modelUrl` valid (diawali `https://appassets.androidplatform.net/costumes/` atau `/costumes/`), pakai `modelUrl`.
     - Else fallback ke `maid`.
   - **Error fallback *(keputusan desain)*:** Bedakan kegagalan aset permanen vs gangguan WebGL sementara:
     - **Permanen** (file hilang/404, `.moc3` corrupt / `internal_model_invalid`, `texture_invalid_after_load`): kirim `costume_load_failed:<id>:<reason>` → `AsistenViewModel` fallback ke `maid`, **menyimpan** `asisten_rem_costume = "maid"` (agar tidak terjadi loop gagal-banner di setiap *cold start*), dan menampilkan banner informatif.
     - **Sementara** (`webgl_context_lost_on_init`, `renderer_gone`): kirim error biasa tanpa `costume_load_failed:` → `AsistenViewModel` **tidak** menimpa `asisten_rem_costume`, sehingga kostum pilihan user tetap tersimpan dan dicoba muat ulang saat reload.
   - Cache-busting saat re-import/restore: tambahkan `?v=<importedAtMs>` saat perlu atau pastikan `destroy({ texture: true, baseTexture: true })` tetap dipanggil saat ganti model.

### 5.4 State Management (`AsistenViewModel`) & UI (`SetelanScreen`)
1. **`AsistenUiState`:**
   - Tambah `val availableCostumes: List<CostumeOption>` (built-in + custom).
   - Tambah `val includeCostumesInManualBackup: Boolean = true` (preferensi tersimpan di `asisten_prefs`, mis. `asisten_backup_include_costumes_manual`).
   - Tambah `val includeCostumesInCloudBackup: Boolean = false` (preferensi tersimpan di `asisten_prefs`, mis. `asisten_backup_include_costumes_cloud` — **default `false`** agar auto-backup cloud tetap ringan dan aman dari OOM).
   - `remCostume` divalidasi terhadap `availableCostumes` saat startup & setelah restore/hapus; bila tidak ditemukan, fallback ke `"maid"`.
2. **Aksi di `AsistenViewModel`:**
   - `refreshCostumes()`
   - `importCostumeZip(uri: Uri)` → jalankan di `Dispatchers.IO`, tampilkan banner sukses/gagal, refresh daftar, opsional langsung pasang kostum baru atau beri aksi pakai (keputusan builder: langsung pasang setelah impor agar terasa responsif).
   - `renameCostume(id: String, newName: String)`
   - `deleteCostume(id: String)`
   - `setRemCostume(costumeId: String)` → lookup `modelUrl` dari `availableCostumes` (fallback ke `"maid"`).
   - `setIncludeCostumesInManualBackup(enabled: Boolean)` & `setIncludeCostumesInCloudBackup(enabled: Boolean)`
3. **Tampilan `Kostum Rem` di `SetelanScreen.kt`:**
   Mengganti baris 2 `SegmentedPillButton` dengan blok yang rapi dan skalabel:
   ```text
   Kostum Rem                          [+ Impor ZIP]
   [ Maid ] [ Swimsuit ] [ Baju Tidur ] [ Wedding Dress ]  (LazyRow / FlowRow)
   <jumlah kostum impor • total MB>    [Kelola]
   ```
   - Klik chip/pill langsung mengganti kostum aktif.
   - Tekan **`+ Impor ZIP`** membuka `ActivityResultContracts.OpenDocument` (`arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")` — beberapa file manager Android memberi MIME `octet-stream` untuk `.zip`).
   - Tekan **`Kelola`** (muncul bila ada ≥ 1 kostum impor) membuka modal/bottom sheet daftar kostum impor berisi nama, ukuran MB, tanggal impor, serta ikon **Ganti Nama** dan **Hapus** (dengan konfirmasi).
   - Teks singkat jika gagal impor menampilkan penyebab yang jelas (mis. file bukan paket Rem Costume Studio, `.moc3` hilang, tekstur tidak ditemukan).

### 5.5 Backup & Restore (`CostumeBackupCodec` + `EcosystemBackupRepository` + `CloudBackupWorker`)
Mengikuti pola `SkillBackupCodec.kt`:

1. **`CostumeBackupCodec.kt`** (`com.ecosystemku.assistant.data.backup`):
   - `const val COSTUME_ZIP_PREFIX = "assistant/costumes/"`
   - `const val COSTUME_META_FILENAME = "costumes_meta.json"`
   - `CostumesBackupMetaDto`:
     ```kotlin
     @Serializable
     data class CostumesBackupMetaDto(
         val version: Int = 1,
         val activeCostumeId: String = "maid",
         val costumes: List<CustomCostumeRecord> = emptyList()
     )
     ```
   - `packCostumeFiles(store: CostumeStore, zos: ZipOutputStream)`: menulis langsung secara *streaming* per file dari disk ke `ZipOutputStream` (hindari menggandakan semua byte di `Map<String, ByteArray>` saat packing).
   - `unpackCostumeFiles(entries/tempDir, store: CostumeStore, meta: CostumesBackupMetaDto?, replaceAll: Boolean)`:
     - Validasi anti Zip-Slip (`..`, slug aman).
     - Hanya menulis file yang diizinkan di bawah `<id>/` (`Character.moc3`, `Character.model3.json`, `Character.physics3.json`, `textures/*.png`).
     - Regenerasi `Character.model3.json` atau validasi bahwa path `assets/live2d/characters/rem/motions/...` konsisten dengan versi aplikasi saat restore (rekomendasi: simpan apa adanya lalu validasi/regenerasi jika path tidak cocok).
     - `replaceAll == true`: **hanya** menghapus kostum lokal yang ada jika `costumes_meta.json` atau minimal 1 file `assistant/costumes/` benar-benar ada di dalam ZIP! Bila ZIP berasal dari backup lama atau backup dengan *switch* kostum mati, kostum lokal **dipertahankan**.
     - `replaceAll == false` (merge): lewati kostum dengan `id` yang sudah ada di lokal, tambahkan kostum yang belum ada, lalu gabungkan `index.json`.
2. **`EcosystemBackupRepository.kt`:**
   - `buildEcosystemZipBytes(updateLocalStamp: Boolean = true, includeCostumes: Boolean = false)`:
     - Bila `includeCostumes == true`, tambahkan `costumes_meta.json` dan stream seluruh `assistant/costumes/<id>/...` ke `ZipOutputStream`.
     - **Catatan keamanan memori:** Karena `buildEcosystemZipBytes` masih mengembalikan `ByteArray` untuk kompatibilitas API existing (`CloudBackupWorker` & `SetelanScreen`), di layar `SetelanBackupDataPage` tampilkan perkiraan ukuran kostum saat *switch* "Sertakan Kostum" diaktifkan, dan saat `importEcosystemZipBytes` membaca `assistant/costumes/`, stream langsung ke file temporer di `cacheDir` (bukan ditampung semua di `Map<String, ByteArray>` di RAM).
   - Di `importEcosystemZipBytes`:
     - Setelah restore kostum selesai *(keputusan desain)*:
       - Bila `replaceAll == true` **dan** backup memuat `costumes_meta.json`: pulihkan `asisten_rem_costume` ke `meta.activeCostumeId` bila kostum tersebut tersedia (built-in atau berhasil direstore), else `"maid"`.
       - Bila `replaceAll == false` (Merge): **pertahankan** kostum aktif user saat ini (selaras dengan pola `do_coach_memory` di `EcosystemBackupRepository.kt`). Hanya gunakan `meta.activeCostumeId` jika kostum aktif user saat ini hilang/tidak valid.
     - Tambah callback `onSyncCostumesAfterImport` di `AsistenCloudBackupDelegate` agar `AsistenViewModel` memanggil `refreshCostumes()` dan me-reload kostum aktif bila berubah.
3. **`CloudBackupWorker.kt` & `AsistenCloudBackupDelegate.kt`:**
   - Satu preferensi `asisten_backup_include_costumes_cloud` (default `false`) sengaja dipakai bersama oleh `CloudBackupWorker.doWork()` maupun `AsistenCloudBackupDelegate.backupToCloudNow()` *(keputusan desain)* karena `GoogleDriveBackupClient` menimpa 1 file backup yang sama di Drive — mencegah upload manual dan auto-backup saling menimpa versi yang berbeda.
   - `AsistenCloudBackupDelegate.buildEcosystemZipBytes()` membaca `asisten_backup_include_costumes_manual` (default `true`).
4. **UI `SetelanBackupDataPage.kt` & `SetelanCloudBackupDialog.kt`:**
   - Tambah 1 baris *switch* **"Sertakan Kostum di Backup ZIP"** (beserta sub-teks ukuran total kostum impor saat ini, mis. `"2 kostum • 5,5 MB"`) di section `BACKUP & RESTORE`.
   - Tambah 1 baris *switch* **"Sertakan Kostum di Cloud Backup"** (default nonaktif, dengan keterangan singkat bahwa switch ini berlaku untuk backup Drive manual maupun terjadwal karena menimpa 1 file yang sama, plus peringatan ringan bila total kostum > 25 MB) di dialog Cloud Backup.

---

## 6. Pengujian & Verifikasi yang Direncanakan

### Unit Tests (JVM)
1. **`CostumeStoreTest`:**
   - Slugifikasi & penamaan otomatis (`rem_baju_tidur_costume.zip` → `"Baju Tidur"`, ID collision → `_2`, `_3`, reserved `"maid"`/`"swimsuit"` tidak bisa tertimpa).
   - Ekstraksi ZIP valid (struktur datar maupun subfolder hingga 3 level).
   - Penolakan Zip-Slip (`../../evil.txt`) dan ZIP tanpa `.moc3` / tekstur.
   - Deduplikasi SHA-256: bila `texture_00.png` & `physics3.json` cocok dengan `rem_swimsuit`, tidak disalin ke `<id>/` dan `model3.json` mereferensikan `../../assets/live2d/characters/rem_swimsuit/...`; bila berbeda, ikut disalin dan direferensikan lokal.
   - Generasi `Character.model3.json`: seluruh grup `Motions` (`idle`, `happy`, `wave`, `explain`, dll.) dan `Groups` (`EyeBlink`, `LipSync`) terwarisi dari `rem/Character.model3.json` dan semua `textures/texture_01..N.png` terdaftar.
   - Rename & delete (termasuk fallback saat kostum aktif dihapus).
2. **`CostumeBackupCodecTest`:**
   - Pack → unpack roundtrip (`replaceAll = true` dan `replaceAll = false` merge).
   - Backup tanpa `costumes_meta.json` / `assistant/costumes/` pada `replaceAll = true` **tidak menghapus** kostum lokal.
   - Zip-Slip pada entry `assistant/costumes/../evil` ditolak.
   - Restorasi `activeCostumeId`: `replaceAll = true` memulihkan `meta.activeCostumeId` (fallback `"maid"` bila tidak ada), sedangkan `replaceAll = false` (Merge) mempertahankan kostum aktif user saat ini selama masih valid.
3. **Verifikasi manual di perangkat dengan 2 ZIP nyata:**
   - Impor `/storage/emulated/0/Download/Traningke3/New/rem_baju_tidur_costume.zip` & `rem_wedding_dress_costume.zip`.
   - Verifikasi `texture_00.png` & `physics3.json` terdeduplikasi (~2,2 MB & ~3,4 MB di storage).
   - Uji ekspresi, kedip mata, lipsync, `wave`, `explain`, dan ganti bolak-balik antar `Maid`, `Swimsuit`, `Baju Tidur`, `Wedding Dress`.
   - Uji Export ZIP v3 dengan switch ON & OFF, hapus salah satu kostum, lalu Restore dan pastikan kostum kembali & langsung bisa dipakai.

---

## 7. Hal yang Diserahkan kepada Builder
- Penamaan final package (`live2d` vs `data/costumes`) dan nama file helper UI (mis. `SetelanCostumeDialog.kt`).
- Pilihan antara `LazyRow` atau `FlowRow` untuk deretan chip kostum di `SetelanScreen.kt` (ikuti gaya visual `ElevatedSurface` / `BorderSubtle` yang sudah ada).
- Implementasi detail batas dekompresi per-entry ZIP dan pembersihan folder `.tmp_*` yatim saat aplikasi start.
- Cara menguji resolusi URL `../../assets/...` vs `/assets/...` di `cubism4.min.js` pada Android WebView (jika salah satu bermasalah di `WebViewAssetLoader`, gunakan bentuk yang teruji mulus).
