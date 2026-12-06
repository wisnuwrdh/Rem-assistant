# Design Spec: Chat Temporary (Read-Only) & Mode Chat Aja (Hide / Show Panggung Rem)

**Tanggal:** 2026-12-06  
**Target Aplikasi:** Asisten Rem Android (`android/app/`)  
**Status:** Disetujui untuk perencanaan & implementasi

---

## 1. Latar Belakang & Tujuan

1. **Mode Chat Aja (Hide / Show Panggung Rem):** Memberi opsi bagi pengguna untuk menyembunyikan panggung karakter Live2D Rem saat ingin fokus membaca/mengetik, menghemat baterai/GPU WebGL, atau saat berada di tempat umum — lalu memunculkannya kembali secara instan tanpa perlu reload model WebGL.
2. **Chat Temporary (Ketat Read-Only):** Memberi ruang obrolan sementara yang tidak meninggalkan jejak di **Log Obrolan**, tidak masuk indeks pencarian SQLite FTS4, tidak terserap ke **Memori Personal / Otak Digital (KG)**, dan tidak mengubah data modul (`Kronik`, `LinkKu`, `CuciMoney+`, `IdeKu`, `Daily OS`, maupun aksi perangkat/skill).

---

## 2. Keputusan Desain & Aturan Perilaku

### A. Mode Chat Aja (Hide / Show Panggung Rem)

1. **Cara Mengaktifkan & Mengembalikan:**
   - **Tombol cepat di header sheet chat** (ikon mata / collapse-expand di baris kontrol atas chat di samping tombol sesi baru & speaker).
   - **Gestur drag pembatas:** Menarik drag bar ke atas melewati ambang (mis. `stageFraction` ditarik di bawah `0.22f`) otomatis memicu hide panggung (masuk Mode Chat Aja). Untuk memunculkan kembali, pengguna mengetuk ikon mata/tampilkan di header chat.
   - Preferensi `isStageHidden` dipersistensikan di `asisten_prefs` (`asisten_stage_hidden`, default `false`).

2. **Siklus Hidup WebView & Baterai (`AndroidView` tetap terpasang):**
   - Jangan me-remove/unmount `AndroidView` dari komposisi Compose agar model Live2D tidak reload ulang saat dimunculkan kembali.
   - Saat `isStageHidden == true`: ciutkan container panggung ke tinggi `0.dp` (bobot `0f` / animasi mulus ke `0.dp`), hentikan timer idle & idle bubble, dan set `stageController.setActive(false)` (mengikuti rumus `isForeground && isAsistenTabActive && !inCall && !isStageHidden`).
   - Saat `isStageHidden == false` kembali: pulihkan tinggi/bobot panggung ke `stageFraction` terakhir (di-clamp `0.35f..0.70f`) dan aktifkan lagi `stageController.setActive(...)`.

3. **Perilaku Suara (Chat Biasa vs Mode Telepon):**
   - Saat `isStageHidden == true` di **chat biasa (`!isCallModeActive`)**: TTS cloud dan voice klip bawaan **otomatis disenyapkan sementara** (`setChatAudioSuppressed(true)`) tanpa menimpa preferensi `asisten_muted` milik pengguna.
   - Saat **Mode Telepon (`isCallModeActive == true`)**: Mode Call tetap berfungsi **100% normal** (karena `RemCallScreen` memakai overlay tersendiri ber-avatar + ring `mouthLevel`), dan **TTS tetap bersuara normal** selama tidak di-mute eksplisit oleh pengguna.
   - Saat Rem dimunculkan lagi (`isStageHidden == false`), suara chat kembali mengikuti preferensi `asisten_muted` dan `isVoiceClipMuted` normal.

---

### B. Chat Temporary (Ketat Read-Only)

1. **Penyimpanan In-Memory Saja (Tidak Masuk Room SQLite):**
   - Dikelola di `AsistenViewModel` melalui `isTemporaryChat: Boolean` di `AsistenUiState` dan `temporaryMessages: MutableStateFlow<List<ChatMessageEntity>>` (hanya di RAM).
   - Pesan awal temporary menampilkan greeting khusus Mode Temporary (dengan id negatif lokal agar stabil untuk `LazyColumn` key, tanpa pernah memanggil `chatDao.insert` / `chatDao.insertSession` / `chatDao.touchSession` / `chatDao.updateRollingSummary` / `chatDao.updateActiveSkills`).
   - File gambar lampiran sementara yang dipilih saat Mode Temporary tetap disimpan sementara untuk keperluan request Vision, lalu **langsung dibersihkan** lewat `deleteUnreferencedAttachments(...)` saat keluar dari Mode Temporary, menekan "Bersihkan Obrolan", atau berganti ke sesi reguler.

2. **Alur Masuk & Keluar:**
   - Dapat dimulai lewat menu titik tiga (`···`) → **"Chat Temporary"** atau tombol aksi cepat di header/dialog *Log Obrolan*.
   - Header sheet menampilkan pill **`Temporary ✕`** + banner ringkas *"Mode Temporary • Ketat Read-Only, riwayat & memori tidak disimpan"*.
   - Ketuk **`✕`** pada pill Temporary (atau memilih sesi lain di *Log Obrolan*) akan menghapus `temporaryMessages` + lampiran temporary dan mengembalikan layar ke sesi obrolan biasa terakhir (`lastRegularSessionId`), dan menutup/restart app otomatis kembali ke sesi biasa (bukan temporary).
   - Opsi `selectMessageChoices(...)` pada pesan assistant di Mode Temporary memperbarui item pesan di `temporaryMessages` (RAM) lalu mengirim balasan lanjutan di sesi temporary yang sama.
   - Opsi `deleteSingleMessage` & `regenerateAssistantMessage` pada Mode Temporary beroperasi pada `temporaryMessages` di RAM.

3. **Ketat Read-Only (Konteks Dibaca, Mutasi Diblokir):**
   - **Boleh membaca konteks:** `RemPromptBuilder` tetap membaca Memori Personal, Peta Pengetahuan, ringkasan modul (`Kronik`, `CuciMoney+`, `IdeKu`, `Daily OS`, `LinkKu`, `Skills`), dan tetap mengizinkan `search_archive` / `read_url` (`[SEARCH:...]`) agar kualitas jawaban tetap setara Rem.
   - **Blokir mutasi level Prompt & Tool:** Ketika `isReadOnlyTemporary == true`:
     - `RemPromptBuilder` menyuntikkan addendum keras `## Mode Obrolan Temporary (Read-Only Ketat)` yang melarang segala pencatatan/perubahan data dan meminta Rem memberi tahu pengguna secara sopan agar pindah ke chat biasa bila ingin mencatat data.
     - `RemChatOrchestrator` membatasi daftar tool native hanya `RemToolDefinitions.READ_ONLY_TOOLS` (`search_archive` dan `read_url`), memblokir seluruh tool mutasi (`manage_*`, `device_action`).
   - **Blokir mutasi level Eksekusi (Defense-in-Depth):**
     - Di `RemChatOrchestrator`: bila model tetap mengeluarkan tag aksi tulis (`[CUCI:...]`, `[KRONIK:...]`, `[IDEKU:...]`, `[DAILYOS:...]`, `[LINKKU:...]`, `[MEMORY:...]`, `[KG:...]`, `[DEVICE:...]`, `[SKILL_SAVE]...[/SKILL_SAVE]`), `actionDispatcher.dispatch(...)` **tidak dipanggil**. Jika respons LLM hanya berisi tag aksi tulis tanpa teks, Rem menampilkan pesan penolakan sopan read-only.
     - Di akhir giliran: `extractAndPersistMemories` (auto-learn memori, KG triple extraction, summary) dan `compactSessionIfNeeded` **tidak dijalankan**.
   - **Mode Call saat Chat Temporary:** Boleh dijalankan (suara TTS tetap aktif saat Mode Call), namun tetap mewarisi `isTemporary = true` sehingga percakapan call temporary tetap tidak disimpan ke database maupun memori.

---

## 3. Pendekatan yang Dipertimbangkan & Ditinggalkan

1. **Unmount `AndroidView` Live2D saat hidden:** Ditolak karena memaksa WebView & aset Live2D reload dari awal saat tombol Show ditekan.
2. **Menyimpan sesi temporary di Room lalu hapus saat keluar:** Ditolak karena berisiko meninggalkan data temporary di SQLite bila aplikasi crash/dimatikan OS dan berpotensi bocor ke FTS4 `[SEARCH:chat|...]`.
3. **Menimpa flag `asisten_muted` pengguna saat hide stage:** Ditolak karena akan merusak preferensi suara pengguna bila aplikasi ditutup saat hidden atau saat berpindah ke/dari Mode Telepon.

---

## 4. Cakupan Non-Goals

- Tidak menambah/mengubah skema tabel Room (`AssistantDatabase` tetap versi 20, nol migrasi SQLite baru).
- Tidak memblokir baca konteks profil/modul di Chat Temporary (pengguna ingin Rem tetap cerdas membaca konteks saat menjawab, hanya dilarang *menulis* atau *mengingat* sesi ini).
- Tidak mengubah tampilan visual inti avatar di `RemCallScreen`.
