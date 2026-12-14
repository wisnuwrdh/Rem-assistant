# Asisten UI Cleanup Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Merapikan penempatan tombol di tab `Asisten` (`AsistenScreen.kt`) dan `BottomNavBar.kt` agar header lebih lega, `+ Skill` pindah ke menu `+` bergaya kartu membulat, `+ Baru` di `Log Obrolan` pindah ke bawah, dan indikator tab bawah tunggal.

**Architecture:** Perubahan terisolasi pada layer UI Compose (`BottomNavBar.kt` dan `AsistenScreen.kt`) plus sinkronisasi dokumentasi di `android/README.md`, tanpa mengubah signature ViewModel ataupun `ReasoningEffortMenuSection` yang dipakai bersama oleh `RemAssistOverlayActivity`.

**Tech Stack:** Kotlin 2.0, Jetpack Compose Material 3 (BOM 2024.10.01), Material Icons Extended.

**Spec:** `docs/superpowers/specs/2026-12-14-asisten-ui-cleanup-design.md`

---

### Task 1: Bersihkan indikator ganda di `BottomNavBar.kt`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/navigation/BottomNavBar.kt`

- [ ] **Step 1: Hapus titik indikator bawah dan sesuaikan padding bawah item tab**
  - Hapus `Spacer(modifier = Modifier.height(4.dp))` dan `Box` titik biru (`Titik indikator bawah menyala`) di `EcosystemBottomNavBar`.
  - Ubah `.padding(bottom = 6.dp)` pada `Column` tab menjadi `.padding(bottom = 8.dp)` dan bersihkan import `CircleShape` jika tidak terpakai lagi.

---

### Task 2: Ringkas header chat, hoist `SkillPickerDialog`, dan rapikan `ActiveSessionSkillsBar`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenScreen.kt`

- [ ] **Step 1: Sederhanakan baris ikon kanan header sheet chat**
  - Ganti 4 ikon (`Add`, `Visibility`, `VolumeUp`, `MoreHoriz`) dengan 2 tombol berjarak nyaman (`34.dp` tap box, `CircleShape`): tombol Obrolan Baru (`Icons.Outlined.AddComment`) dan tombol menu `...` (`Icons.Outlined.MoreHoriz`).
  - Gaya `DropdownMenu` menu `...` memakai `RoundedCornerShape(18.dp)`, `ElevatedSurface`, dan `BorderLight`.

- [ ] **Step 2: Hoist `showSkillPicker` ke `AsistenScreen` dan sembunyikan baris `+ Skill` saat kosong**
  - Tambah `var showSkillPicker by remember { mutableStateOf(false) }` di `AsistenScreen`.
  - Tampilkan `ActiveSessionSkillsBar` hanya saat `uiState.skillsEnabled && activeSkillIds.isNotEmpty()`.
  - Hapus chip `+ Skill` dari `ActiveSessionSkillsBar` dan pindahkan rendering `SkillPickerDialog` ke level `AsistenScreen`.

---

### Task 3: Perbarui menu `+` di `ChatInputCapsule` bergaya kartu membulat dengan ikon lingkaran

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenScreen.kt`

- [ ] **Step 1: Tambah parameter `showSkillsAction`, `activeSkillsCount`, dan `onOpenSkillPicker` ke `ChatInputCapsule`**
- [ ] **Step 2: Render `DropdownMenu` `+` dengan sudut membulat (`RoundedCornerShape(22.dp)`), ikon lingkaran halus (`AttachMenuRowIcon`), label ringkas (`Kamera`, `Galeri`, `Dokumen`, `Skill`), serta bagian `Tingkat penalaran` yang tetap dapat memilih preset (`Otomatis`, `Rendah`, `Sedang`, `Tinggi`).**

---

### Task 4: Pindahkan `+ Baru` ke bawah di `ChatSessionsDialog` & rapikan jarak aksi baris

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenScreen.kt`

- [ ] **Step 1: Hapus tombol `+ Baru` dari header atas `ChatSessionsDialog`**
- [ ] **Step 2: Taruh tombol pill `+ Baru` di baris footer bawah sejajar `Tutup` (`Arrangement.SpaceBetween`) dan perbesar area sentuh ikon edit & hapus (`28.dp` dengan jarak `6.dp`).**

---

### Task 5: Sinkronkan dokumentasi `android/README.md`

**Files:**
- Modify: `android/README.md`

- [ ] **Step 1: Perbarui deskripsi kontrol header chat, menu `+` (termasuk `Skill`), dan `ActiveSessionSkillsBar` agar akurat dengan UI baru.**
