# Desain Fitur Kalender Jadwal di Tab To-Do & Top Bar Settings (Daily OS)

**Tanggal:** 2026-12-13
**Ukuran Pekerjaan:** Perubahan kecil (terfokus pada UI layer `ui/apps/dailyos/` + sinkronisasi `README.md`, tanpa migrasi database Room).

## 1. Tujuan & Alasan (*Intent & Why*)
Pengguna membutuhkan visual kalender di **Daily OS** untuk merencanakan dan melihat tugas apa saja yang harus dikerjakan pada tanggal tertentu—bukan sekadar daftar prioritas yang menumpuk. Di saat yang sama, bottom navigation bar Daily OS sudah penuh dengan 5 tab (`Habit`, `To-Do`, `Statistik`, `AI`, `Setting`), sehingga penambahan navigasi baru tidak boleh mempersempit bottom bar.

## 2. Ruang Lingkup (*Goals, Non-Goals, Anti-Goals*)
- **Goals:**
  - Memindahkan akses halaman `Setting` ke tombol ikon gear (`Icons.Outlined.Settings`) di **Top Bar** sebelah tombol tema, sehingga bottom bar menyisakan **4 tab utama** (`Habit`, `To-Do`, `Statistik`, `AI`).
  - Menambahkan toggle tampilan **`Daftar` | `Kalender`** di dalam tab **`To-Do`** (`TodoTabContent`).
  - Membangun kartu kalender di tab `To-Do` dengan bahasa desain yang sama persis dengan `CalendarCard` di tab `Statistik` (navigasi bulan `<` `>`, header hari `S S R K J S M`, grid tanggal dengan penanda hari ini & tanggal terpilih, titik warna indikator, serta panel detail di bawah garis pemisah).
  - Menampilkan daftar To-Do yang jatuh tempo (`deadline == selectedDate`) pada tanggal terpilih, beserta tombol tambah cepat (`+` / FAB) yang otomatis mengisi `deadline` ke tanggal tersebut.
  - Menyediakan daftar ringkas tugas yang belum punya tanggal (*Belum Dijadwalkan*) di bawah detail tanggal agar tugas bisa dijadwalkan ke tanggal terpilih dalam satu tap.
- **Non-Goals:**
  - Tidak mengubah skema database Room (`AssistantDatabase` v22) atau format backup JSON v3.
  - Tidak menambahkan slot jam spesifik (`HH:mm`) atau time-blocking per jam pada iterasi ini.
  - Tidak mengubah fungsi `CalendarCard` riwayat habit di tab `Statistik`.
- **Anti-Goals:**
  - Menambah tab ke-6 di bottom bar.
  - Membuat entitas jadwal terpisah yang menduplikasi fungsi `DailyOsTodoEntity`.

## 3. Batasan (*Constraints*)
- Memanfaatkan `DailyOsTodoEntity.deadline` (`YYYY-MM-DD`) yang sudah ada agar tetap kompatibel dengan AI Smart To-Do, backup JSON v3, sinkronisasi KontenKu (`dailyOsTodoId`), dan protokol chat Rem (`[DAILYOS:TODO]`).
- Mengikuti palet `DailyOsThemePalette` (mode terang & gelap) dan komponen di `DailyOsScreen.kt` serta `DailyOsModals.kt`.

## 4. Pendekatan yang Dipertimbangkan (*Approaches*)
1. **Pendekatan A — Berbasis Tanggal via `deadline` yang sudah ada (Dipilih):**
   - *Mekanisme:* Menggunakan field `deadline` (`YYYY-MM-DD`) pada `DailyOsTodoEntity` sebagai tanggal jadwal. Titik indikator di kalender menampilkan warna prioritas tugas (`urgent`, `soon`, `normal`) pada tanggal terkait.
   - *Trade-off:* Tidak ada jam spesifik, namun nol perubahan skema DB/migrasi dan langsung sinkron dengan seluruh fitur AI & chat Rem yang sudah berjalan.
2. **Pendekatan B — Tanggal + Jam Spesifik (`HH:mm`):**
   - *Mekanisme:* Menambah field waktu di `DailyOsTodoEntity` beserta migrasi Room v22 -> v23, pembaruan backup codec, dan time picker.
   - *Trade-off:* Lebih detail untuk agenda jam-jaman, tetapi memperbesar cakupan ke lapisan database, backup, dan AI parser yang belum dibutuhkan saat ini.

**Alasan Pilihan:** Pendekatan A dipilih oleh pengguna karena ringan, langsung selaras dengan pola `CalendarCard` di Statistik, dan menjaga kesederhanaan model To-Do Daily OS.

## 5. Detail Desain & Keputusan (*Design Decisions*)
- **Top Bar & Navigasi Settings:**
  - Top Bar kanan menampilkan tombol Pengaturan (ikon `Icons.Outlined.Settings`) di sebelah kiri tombol ganti tema.
  - Bottom bar menampilkan 4 tab: `Habit`, `To-Do`, `Statistik`, `AI`.
  - *(Keputusan builder)* Saat halaman `SETTINGS` dibuka dari Top Bar, ikon Pengaturan diberi highlight aktif (`pal.accent` / `pal.surface2` aktif), dan menekan tombol back sistem (`BackHandler`) atau tombol Pengaturan lagi akan kembali ke tab utama sebelumnya (alih-alih langsung keluar dari Daily OS).
- **Tab `To-Do` (`Daftar` | `Kalender`):**
  - Di atas konten `TodoTabContent` terdapat segmented toggle `Daftar` | `Kalender` (menggunakan container `pal.surface2` + pill aktif `pal.accent` / `pal.surface`).
  - Saat mode `Daftar` aktif: perilaku sama seperti sebelumnya (grup `Hari Ini`, `Minggu Ini`, `Nanti`, dan `SELESAI`).
  - Saat mode `Kalender` aktif:
    - Menampilkan kartu kalender bergaya `CalendarCard` dengan judul `"Kalender Jadwal"`, tombol `<` / `>` pindah bulan, header `S S R K J S M`, dan grid tanggal.
    - Setiap tanggal menampilkan hingga 3 titik warna dari tugas di tanggal tersebut (`pal.urgent`, `pal.soon`, `pal.normal`; tugas selesai tetap bisa ditandai atau diredupkan).
    - Di bawah pemisah kartu terdapat header tanggal terpilih (mis. `"Senin, 14 Desember"`) dan tombol cepat `"+ Jadwalkan"` yang membuka `TodoEditorModal` dengan `initialDeadline = selectedTodoDate`. FAB `+` di mode `Kalender` juga otomatis mengisi `initialDeadline = selectedTodoDate`.
    - Daftar tugas pada tanggal terpilih memakai `TodoCard` yang sama (bisa centang selesai, buka subtask, edit/ubah tanggal, geser, hapus).
    - *(Keputusan builder)* Di bawah kartu kalender, jika ada tugas aktif (`!done`) yang `deadline`-nya masih kosong, tampilkan kartu ringkas `"Belum Dijadwalkan (N)"` (bisa dilipat) dengan tombol tap `"Taruh di Tgl Ini"` untuk mengisi `deadline = selectedTodoDate` secara instan.
- **Integrasi `TodoEditorModal` (`DailyOsModals.kt`):**
  - Menambah parameter opsional `initialDeadline: String = ""` agar saat `editTodo == null`, field `deadline` otomatis terisi tanggal terpilih di kalender.

## 6. Yang Tersisa untuk Implementasi (*Left to Builder*)
- Menyesuaikan tata letak Top Bar, Bottom Bar 4 tab, dan `BackHandler` di `DailyOsScreen.kt`.
- Menambahkan state `todoViewMode`, `todoCalMonth`, dan `selectedTodoDate` di `DailyOsScreen.kt`.
- Mengimplementasikan `TodoCalendarCard` dan integrasi `initialDeadline` di `TodoEditorModal` (`DailyOsModals.kt`), serta helper kecil jika dibutuhkan (mis. update deadline 1-tap via `actions.onSaveTodo`).
- Memperbarui dokumentasi modul Daily OS di `README.md`.
