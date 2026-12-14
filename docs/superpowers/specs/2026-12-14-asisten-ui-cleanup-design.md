# Design Spec: Pembersihan UI Tab Asisten & Navigasi Bawah

**Tanggal:** 2026-12-14  
**Target Aplikasi:** Asisten Rem Android (`android/app/`)  
**Status:** Disetujui untuk implementasi

---

## 1. Latar Belakang & Tujuan

Menjadikan tampilan tab **Asisten** lebih bersih, lega secara vertikal (mengingat separuh layar atas dipakai panggung Live2D Rem), serta ramah jempol dengan mengadaptasi pola minimalis dari Gemini dan ChatGPT tanpa menghilangkan fitur atau tab yang sudah ada.

---

## 2. Perubahan Desain

### A. Header Sheet Chat (`AsistenScreen.kt`)
- Pertahankan pill kiri (`Log Obrolan` atau `Temporary ✕`).
- Ringkas deretan 4 ikon di kanan (`+`, mata, speaker, `...`) menjadi **2 tombol saja** dengan area sentuh nyaman (`34.dp`):
  1. **Obrolan Baru** memakai ikon `AddComment` (bubble chat + `+`) agar berbeda jelas dengan `+` lampiran di input bar.
  2. **Opsi Obrolan (`...`)** yang tetap menampung seluruh aksi sekunder (*Obrolan Baru*, *Obrolan Temporary*, *Sembunyikan/Tampilkan Panggung Rem*, *Log Obrolan*, *Mute TTS*, *Voice Klip*, *Bersihkan Obrolan*).

### B. Baris Skill (`ActiveSessionSkillsBar` → Menu `+`)
- Hilangkan baris tombol `+ Skill` yang berdiri sendiri di bawah header saat belum ada skill aktif.
- `ActiveSessionSkillsBar` hanya tampil ketika `uiState.skillsEnabled && activeSkillIds.isNotEmpty()`.
- Pemicu **"Skill"** (*Pin Skill ke Sesi Ini*) dipindahkan ke dalam menu `+` di `ChatInputCapsule`, dan dialog pemilih skill di-hoist ke `AsistenScreen`.

### C. Menu `+` Input Bar (`ChatInputCapsule`)
- Ubah tampilan `DropdownMenu` menjadi kartu membulat (`RoundedCornerShape(22.dp)`, `ElevatedSurface`, border `BorderLight`).
- Gunakan wadah ikon lingkaran (`34.dp`, `CircleShape`, `TextPrimary.copy(alpha = 0.08f)`) dan label singkat:
  - `Kamera`
  - `Galeri`
  - `Dokumen` *(ringkas tanpa daftar ekstensi panjang)*
  - `Skill` *(tampil jika ada skill aktif yang bisa dipilih; menampilkan jumlah skill aktif bila > 0)*
  - `Tingkat penalaran` *(tetap dapat diperluas untuk memilih `Otomatis`, `Rendah`, `Sedang`, `Tinggi`)*

### D. Modal `Log Obrolan` (`ChatSessionsDialog`)
- Pindahkan tombol **`+ Baru`** dari pojok kanan atas ke bagian bawah modal (sejajar di kiri dengan **`Tutup`** di kanan) agar mudah dijangkau jempol.
- Beri jarak dan area sentuh lebih aman pada ikon edit & hapus di setiap kartu sesi.

### E. Navigasi Bawah (`BottomNavBar.kt`)
- Pertahankan **3 tab** (`Asisten`, `Apps`, `Setelan`).
- Hapus titik indikator biru duplikat di bawah teks tab aktif sehingga hanya memakai satu indikator garis biru di atas ikon.

---

## 3. Non-Goals
- Tidak mengubah fungsi bisnis/orchestrator, skema Room, maupun `RemAssistOverlayActivity` (menjaga kompatibilitas `ReasoningEffortMenuSection`).
- Tidak menghapus tab navigasi atau fitur kontrol suara/stage (tetap dapat diakses lewat menu `...`).
