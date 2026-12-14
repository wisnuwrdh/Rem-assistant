# Rancangan Fitur `@playmusic` Berbasis Izin Folder SAF & Filter Format Musik

**Tanggal:** 2026-12-14  
**Status:** Disetujui untuk implementasi (Pendekatan A)

## Latar Belakang & Tujuan
Sebelumnya, `LocalMusicRepository.queryTracks` memindai seluruh penyimpanan perangkat lewat `MediaStore.Audio.Media` (`IS_MUSIC != 0` dan `DURATION >= 5000`), tanpa filter folder maupun filter ekstensi/format audio. Akibatnya, file rekaman suara (seperti `.amr`, `.3gp`, atau rekaman `.m4a`/voice note di luar folder musik) ikut terindeks dan dapat terputar oleh Rem.

Tujuan pembaruan ini:
1. Membatasi pemindaian musik lokal **hanya** ke folder yang diberi izin oleh pengguna melalui Android Storage Access Framework (`OpenDocumentTree`), misalnya `Internal Storage/Music` beserta seluruh subfoldernya (`Music Classic`, `Music Favorite`, `Music phonk`, dll.).
2. Memfilter file agar hanya format musik standar yang diambil dan mengabaikan format rekaman suara maupun klip audio singkat (`< 5 detik`).
3. Mengindeks nama subfolder sebagai metadata pencarian (`LocalMusicTrack.folderName`) sehingga perintah seperti `@playmusic phonk` atau permintaan natural *"Rem, putarin music favorite"* dapat mencocokkan lagu berdasarkan nama subfolder.

## Pendekatan yang Dipilih
**Pendekatan A — Izin Folder SAF (`OpenDocumentTree`) + Filter Format Musik Bersih**

- **Alternatif yang ditolak:** Filter `MediaStore` berbasis `RELATIVE_PATH LIKE 'Music/%'` tetap membutuhkan izin media global `READ_MEDIA_AUDIO` dan mengunci sumber ke satu pola path tertentu.
- **Alasan memilih Pendekatan A:** Sesuai dengan pola SAF yang sudah dipakai di `ExternalSkillSyncManager`, tidak memerlukan izin `READ_MEDIA_AUDIO` global, memisahkan folder musik secara tegas dari folder rekaman/WhatsApp, mendukung subfolder custom, serta kompatibel dengan pemilihan file satuan (`OpenMultipleDocuments`) yang sudah ada.

## Desain Komponen

### 1. `LocalMusicRepository` & `LocalMusicSearchHelpers`
- Tambahkan `val folderName: String = ""` pada `LocalMusicTrack`.
- Tambahkan whitelist format musik di `LocalMusicSearchHelpers`:
  - Ekstensi yang diizinkan: `mp3`, `flac`, `wav`, `aac`, `ogg`, `opus`, `m4a`.
  - MIME fallback (jika ekstensi kosong): `audio/*` kecuali `audio/amr`, `audio/amr-wb`, `audio/3gpp`, `audio/3gpp2`.
  - File dengan durasi metadata `1..4999 ms` diabaikan.
- Perbarui `LocalMusicSearchHelpers.scoreMatch` untuk ikut memberi bobot pada `folderName` (skor 80 jika persis, 55 jika mengandung kata kunci, serta ikut masuk pencocokan multi-token).
- Persistensi folder SAF di `SharedPreferences` (`music_library_prefs`):
  - `getLinkedMusicTreeUri`, `getLinkedMusicFolderLabel`, `hasLinkedMusicFolder` (memverifikasi `persistedUriPermissions`), `saveLinkedMusicFolder` (`takePersistableUriPermission`), dan `clearLinkedMusicFolder`.
- `queryTracks(context, limit, forceRefresh)`:
  - Memindai folder SAF & subfolder secara rekursif via `DocumentsContract` (abaikan folder tersembunyi berawalan `.`, lindungi siklus `docId`), mengekstrak metadata via `MediaMetadataRetriever`, menyaring format & durasi, mengurutkan berdasarkan `(folderName, title)`, dan menyimpan cache sementara di memori.

### 2. `AsistenViewModel` & `AsistenUiState`
- Tambahkan `linkedMusicFolderName: String? = null` pada `AsistenUiState`.
- Perbarui `openMusicPickerSheet(forceRefresh)`, `onMusicFolderPicked(treeUri)`, `unlinkMusicFolder()`, `refreshMusicLibrary()`, dan `playLocalMusicByQuery(rawQuery)` agar seluruh alur (`@playmusic`, `[DEVICE:PLAY_MUSIC|...]`, dan `play_music`) memakai folder SAF terhubung.
- Jika folder belum dipilih saat ada permintaan lagu (`playLocalMusicByQuery`), simpan `pendingMusicQueryAfterPermission` lalu buka `MusicLibrarySheet` untuk memilih folder; begitu folder dipilih, pemutaran lagu otomatis dilanjutkan.

### 3. `ListeningPlayerSheet` (`MusicLibrarySheet`), `AsistenScreen`, & `MainActivity`
- `MusicLibrarySheet` menyediakan tombol **"Pilih Folder Musik"** (`ActivityResultContracts.OpenDocumentTree()`) saat belum ada folder terhubung.
- Saat folder sudah terhubung, tampilkan bar info folder aktif (`Folder: <nama>`) beserta aksi **Refresh**, **Ganti**, dan **Putus**, serta tampilkan nama subfolder pada baris lagu bila tersedia.

### 4. `LocalArchiveSearchEngine`
- Scope `[SEARCH:device|music ...]` memeriksa `LocalMusicRepository.hasLinkedMusicFolder(appContext)`. Jika belum terhubung, mengembalikan pesan informatif tanpa meminta `READ_MEDIA_AUDIO`. Jika sudah terhubung, menampilkan hasil beserta info subfolder.

## Verifikasi & Dokumentasi
- Tambahkan unit test di `LocalMusicSearchHelpersTest.kt` untuk filter ekstensi/MIME rekaman vs musik serta pencocokan lagu berdasarkan `folderName`.
- Sinkronkan dokumentasi di `README.md` dan `android/README.md`.
