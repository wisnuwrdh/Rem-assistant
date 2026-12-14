# Rencana Implementasi: `@playmusic` Berbasis Izin Folder SAF & Filter Format Musik

**Spec:** `docs/superpowers/specs/2026-12-14-playmusic-saf-folder-design.md`

## Langkah Implementasi

1. **Repository & Filter Pencarian (`LocalMusicRepository.kt`)**
   - Tambah `folderName: String = ""` pada `LocalMusicTrack`.
   - Tambah `ALLOWED_MUSIC_EXTENSIONS` & `isAllowedMusicFile()` di `LocalMusicSearchHelpers`.
   - Update `scoreMatch()` untuk memperhitungkan `folderName`.
   - Tambah manajemen folder SAF (`hasLinkedMusicFolder`, `getLinkedMusicFolderLabel`, `saveLinkedMusicFolder`, `clearLinkedMusicFolder`) serta pemindaian rekursif `DocumentsContract` + ekstraksi metadata + cache di `LocalMusicRepository.queryTracks`.

2. **State & Logika ViewModel (`AsistenViewModel.kt`)**
   - Tambah `linkedMusicFolderName: String? = null` di `AsistenUiState`.
   - Update `openMusicPickerSheet`, `playLocalMusicByQuery`, dan tambahkan `onMusicFolderPicked`, `refreshMusicLibrary`, `unlinkMusicFolder`.

3. **UI Pemilih Folder & Library (`ListeningPlayerSheet.kt`, `AsistenScreen.kt`, `MainActivity.kt`)**
   - Update `MusicLibrarySheet` dengan `ActivityResultContracts.OpenDocumentTree()`, banner/bar folder aktif (Refresh / Ganti / Putus), serta tampilan nama subfolder di daftar lagu.
   - Sambungkan callback baru melalui `AsistenScreen` dan `MainActivity`.

4. **Pencarian Arsip Perangkat (`LocalArchiveSearchEngine.kt`)**
   - Sesuaikan cabang `wantMusic` agar memakai status folder SAF `LocalMusicRepository` dan menampilkan `folderName`.

5. **Unit Test & Sinkronisasi Dokumentasi**
   - Perbarui `LocalMusicSearchHelpersTest.kt` untuk filter format musik dan pencarian berdasarkan `folderName`.
   - Perbarui `README.md` dan `android/README.md`.
