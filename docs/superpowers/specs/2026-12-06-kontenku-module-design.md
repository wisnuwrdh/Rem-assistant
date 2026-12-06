# Design Spec: Modul KontenKu (Studio Strategi & Produksi Konten)

**Tanggal:** 2026-12-06  
**Target Aplikasi:** Asisten Rem Android (`android/app/`)  
**Referensi Konsep:** Adaptasi inti strategis [`plan.md`](file:///storage/emulated/0/Download/tiktok-analyzer-main/plan.md) (Konten Analyzer) + pola *Notion Creator OS*, *Typefully*, *Taplio*, *Jasper*, dan *Voice-to-Script*  
**Status:** Disetujui untuk perencanaan & implementasi (siap masuk tahap `writing-plans` bila pengguna ingin eksekusi)

---

## 1. Latar Belakang & Tujuan (*Intent & Why*)

Pengguna sudah memiliki PWA *Konten Analyzer* dengan fitur analitik, *persona*, *pilar konten*, *funnel*, *repurpose*, *review mingguan*, dan *calendar planner*. Namun, analitik angka mentah (grafik *retention*, *watch time*, sumber *traffic*) jauh lebih lengkap tersedia langsung di **TikTok Studio** atau **Instagram Insights**, sedangkan API pihak ketiga membatasi metrik tersebut.

Nilai unik yang justru belum dimiliki aplikasi sosmed bawaan adalah **ruang strategi, penulisan skrip, dan pembelajaran pribadi** yang terhubung langsung ke asisten suara & memori pengguna (**Rem**). Modul **KontenKu** hadir sebagai modul native baru di [`AppsHubScreen`](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/apps/AppsHubScreen.kt) untuk menyatukan alur dari **ide suara $\rightarrow$ skrip & hook $\rightarrow$ jadwal upload $\rightarrow$ evaluasi hasil** dalam satu ekosistem lokal.

### Goals
1. Menyediakan antarmuka 3 tab yang ringkas dan mobile-friendly di Jetpack Compose: **Dapur Konten**, **Jadwal**, dan **Profil & Catatan**.
2. Memanfaatkan keunggulan unik Rem (**Mode Telepon / Input Suara** dan **Vision / baca gambar**) untuk *Voice-to-Script* dan bedah *screenshot* insight dari TikTok Studio / IG Insights.
3. Menyimpan konteks brand (*tone*, audiens, persona, pilar, pantangan, pustaka CTA) agar skrip yang dihasilkan Rem konsisten dan tidak generik.
4. Menyatukan seluruh data konten ke `AssistantDatabase` (Room SQLite + FTS4) sehingga otomatis ikut dalam backup **Ecosystem ZIP v3** dan **Google Drive Backup**, serta memakai konfigurasi LLM BYOK Rem (`ApiKeyStore`).

### Non-Goals
* Tidak memindahkan fitur OAuth atau *sync* API TikTok, Instagram, dan Threads (`api/tiktok-*`, `api/instagram-*`, `api/threads-*`) maupun backend Vercel ke dalam aplikasi Android.
* Tidak membuat ulang dashboard grafik performa harian atau *bulk metrics table* yang bersaing dengan TikTok Studio / IG Insights.
* Tidak menyediakan fitur *auto-posting* langsung ke media sosial.

### Anti-Goals
* **Jangan menambah pengaturan API key terpisah** di dalam modul (harus memakai konfigurasi LLM BYOK utama Rem).
* **Jangan menyuntikkan seluruh skrip dan bank hook ke setiap giliran chat biasa** (wajib lewat *selective budgeting* agar token tidak boros).
* **Jangan menulis atau mengubah jadwal/draf dari saran UI AI secara diam-diam** (tetap *human-in-the-loop*: preview & konfirmasi pengguna; di chat wajib mengikuti protokol aksi eksplisit dan tetap terblokir pada *Chat Temporary Read-Only*).

---

## 2. Pendekatan yang Dipertimbangkan & Keputusan

| Pendekatan | Kelebihan | Alasan Dipilih / Ditolak |
| --- | --- | --- |
| **A. Embed PWA `index.html` via WebView** | UI 100% identik tanpa menulis ulang ke Compose | **Ditolak:** Storage `IndexedDB` terpisah dari Room & backup ZIP v3, masih membawa UI analitik & OAuth sosmed yang tidak terpakai, serta sulit diintegrasikan dengan Mode Telepon dan `Daily OS`. |
| **B. Hanya `IdeKu` + Custom `SKILL.md`** | Nol migrasi database & nol UI baru | **Ditolak sebagai solusi akhir:** Cukup untuk catatan lepas, tetapi tidak punya pipeline produksi 4 tahap, struktur skrip *Hook/Body/CTA*, kalender seimbang per tujuan, dan *Brand IQ* terstruktur. |
| **C. Modul Native Ringan `KontenKu` + Skill `kontenku-strategist`** | Terintegrasi penuh ke Room, Backup, Mode Telepon, Vision, dan `Daily OS`; UI fokus & ringan untuk layar HP | **Dipilih:** Mengambil nilai strategis tertinggi tanpa beban *maintenance* API sosmed eksternal. |

---

## 3. Desain Pengalaman Pengguna & Layar (`ui/apps/kontenku/`)

Modul ditambahkan sebagai kartu baru di [`AppsHubScreen`](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/apps/AppsHubScreen.kt) dengan token aksen warna baru di [`Color.kt`](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/theme/Color.kt) (usulan: `AppKontenKu`).

### Tab 1: `Dapur Konten` (Pipeline Produksi)
Menampilkan kartu konten yang dikelompokkan ke dalam **4 tahap status**:
1. `IDEA` (*Masih Ide*)
2. `SCRIPTING` (*Lagi Ditulis*)
3. `READY` (*Siap Posting*)
4. `PUBLISHED` (*Sudah Tayang*)

**Field per item konten:**
* `title`: Judul singkat konten.
* `platform` & `format`: Misal `TikTok` (`Video`, `Foto/Carousel`), `Instagram` (`Reels`, `Carousel`, `Foto`), `Threads` (`Post`, `Thread`), `X` (`Post`, `Thread`), `YouTube` (`Shorts`, `Video`).
* `pillar`: Topik utama (dipilih dari daftar pilar di Tab 3).
* `funnel`: Disajikan di UI dengan label mudah dipahami (menyimpan kode internal agar selaras dengan strategi):
  * `TOFU` — *Tarik Orang Baru*
  * `MOFU` — *Beri Edukasi*
  * `BOFU` — *Jualan / Ajak Beli*
* Skrip 3 bagian:
  * `hook`: Kalimat pembuka (0–3 detik pertama / baris pertama).
  * `body`: Isi utama / poin / teks per slide.
  * `cta`: Penutup / ajakan (*Call to Action*), dengan tombol pilih cepat dari *CTA Library*.
* `scheduledDate`: Tanggal rencana tayang (`YYYY-MM-DD`, opsional).
* `parentContentId`: Opsional, menautkan konten hasil *repurpose* ke konten induknya (*1-to-Many*).
* `dailyOsTodoId`: Opsional, ID to-do `Daily OS` jika pengingat jadwal sudah dibuat.

**Aksi AI langsung di kartu/sheet edit konten:**
* **"3 Variasi Pembuka"**: Menghasilkan 3 opsi *hook* dengan pendekatan berbeda (mis. penasaran, cerita, *contrarian*) untuk dipilih pengguna ke field `hook`.
* **"Ubah ke Format Lain" (*Repurpose*)**: Memilih target platform/format lain $\rightarrow$ preview hasil konversi $\rightarrow$ simpan sebagai item baru bertaut `parentContentId`.
* **"Poles Bareng Rem" (*Navigation Handoff*)**: Menutup/keluar dari `KontenKuScreen` dan berpindah ke layar chat utama [`AsistenScreen`](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenScreen.kt) dengan sesi khusus/baru yang sudah disuntik konteks item konten terkait (dan mengaktifkan skill `kontenku-strategist`), sehingga pengguna bisa langsung berdiskusi lewat teks, suara, maupun **Mode Telepon**, lalu Rem memperbarui draf lewat `manage_konten` / `[KONTEN:EDIT_DRAFT]`.

### Tab 2: `Jadwal` (Kalender Mingguan)
* **Tampilan Mingguan (Senin–Minggu):** Menampilkan daftar konten yang memiliki `scheduledDate` pada minggu terpilih (bisa geser minggu sebelumnya/berikutnya).
* **Indikator Keseimbangan:** Bar ringkas di bagian atas menampilkan komposisi minggu aktif untuk 3 tujuan (`Tarik Orang Baru · Edukasi · Jualan`) dan sebaran pilar, agar ketimpangan (mis. terlalu banyak konten jualan) langsung terlihat.
* **Tombol "Bantu Atur Jadwal":** Mengambil daftar item `IDEA`/`SCRIPTING` yang belum punya tanggal + Brand IQ $\rightarrow$ AI mengusulkan pasangan `(contentId, scheduledDate)` dalam sheet preview ber-checkbox $\rightarrow$ setelah pengguna konfirmasi, tanggal disimpan ke item terkait.
* **Sinkron ke `Daily OS`:** Opsi pada item terjadwal untuk membuat/memperbarui tugas pengingat di `DailyOsDao` pada `scheduledDate` tersebut (beserta notifikasi lokal Daily OS yang sudah ada).

### Tab 3: `Profil & Catatan` (Brand IQ, Bank Hook, & Evaluasi)
1. **Identitas Konten (*Brand IQ*):**
   * `audienceSummary`: Deskripsi singkat target penonton utama.
   * `brandTone`: Gaya bahasa/kepribadian akun.
   * `guardrails`: Daftar kata, klaim, atau gaya yang **harus dihindari** saat AI menulis skrip.
   * `pillars`: Daftar 3–5 topik utama akun (dengan tombol saran AI opsional seperti di `plan.md` Fase 8a).
   * `personas`: Maksimal 3 persona ringkas (`name`, `ageRange`, `painPoints`, `favoriteWords`).
   * `ctaTemplates`: Daftar kalimat penutup / *auto-plug* siap tempel (dikelompokkan atau diberi label tujuan).
2. **Gudang Pembuka (*Bank Hook / Swipe File*):**
   * Koleksi referensi pembuka yang bagus dengan kategori pola: `Curiosity`, `Contrarian`, `Pain-Point`, `Story/Result`, `Lainnya`.
   * Dapat ditambah manual, disimpan dari chat Rem, atau diimpor cepat dari bookmark publik `LinkKu` (mengambil judul/catatan/URL).
3. **Catatan Hasil (*Evaluasi Setelah Tayang*):**
   * Daftar catatan pembelajaran per konten `PUBLISHED` (`learningNote`) maupun review mingguan (**Keep / Stop / Iterate**).
   * Mendukung field opsional `targetNote` & `actualNote` (mis. untuk konten `BOFU` yang punya target konversi spesifik).
   * **Bedah *Screenshot* Insight lewat Chat Rem Utama:** Pengguna tidak perlu *image picker* baru di `KontenKuScreen`; cukup kirim *screenshot* TikTok Studio / IG Insights lewat lampiran gambar di chat utama `AsistenScreen` (pipeline Vision `VisionPayloadHelper` yang sudah ada). Rem membaca metriknya, merumuskan *Keep/Stop/Iterate*, lalu menyimpan ke `learningNote`/`reviewsJson` via `manage_konten`. Pada kartu `PUBLISHED` di Tab 3 cukup disediakan tombol pintas **"Evaluasi di Chat Rem"** (memakai *navigation handoff* yang sama).

---

## 4. Arsitektur Data, Prompt, & Ekosistem Rem

### A. Skema Database (`AssistantDatabase` v20 $\rightarrow$ v21)
Penambahan **3 Entity** + **1 FTS4 Virtual Table** dan `MIGRATION_20_21`:
1. `ContentProfileEntity` (`content_profiles`): `id`, `audienceSummary`, `brandTone`, `guardrails`, `pillarsJson`, `personasJson`, `ctaTemplatesJson`, `reviewsJson`, `updatedAt`.
2. `ContentItemEntity` (`content_items`): `id`, `title`, `platform`, `format`, `status`, `pillar`, `funnel`, `hook`, `body`, `cta`, `scheduledDate`, `parentContentId`, `dailyOsTodoId`, `targetNote`, `actualNote`, `learningNote`, `origin`, `createdAt`, `updatedAt`.
3. `ContentHookEntity` (`content_hooks`): `id`, `patternType`, `hookText`, `sourceUrl`, `notes`, `createdAt`.
4. `ContentItemFtsEntity` (`content_items_fts`, `@Fts4(contentEntity = ContentItemEntity::class)`): mengindeks `title`, `pillar`, `hook`, `body`, `learningNote` beserta trigger sinkronisasi SQLite seperti `KronikFtsEntity` dan `IdekuFtsEntity`.

### B. Integrasi ke Pipeline AI Rem
* **Selective Context Budgeting (`RemPromptBuilder`):**
  * Tambah `FocusDomain.KONTEN` pada [`RemPromptBuilder`](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt).
  * Jika pesan tidak membahas konten dan skill `kontenku-strategist` tidak aktif: cukup sisipkan 1 baris ringkas (mis. jumlah draft aktif & jadwal terdekat hari ini).
  * Jika relevan: suntikkan `Brand IQ` (tone, audience, guardrails, pillars, maks 1 persona utama), rasio funnel minggu ini, dan hingga 8 item terbaru/terdekat (`IDEA`/`SCRIPTING`/`READY`).
* **Built-in Skill (`assets/skills/kontenku-strategist.md`):**
  * Masuk ke daftar `BUILTIN_IDS` di [`RemSkillRegistry.kt`](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/skills/RemSkillRegistry.kt) dengan trigger seputar konten, skrip, hook, reels, tiktok, threads, ide konten, evaluasi postingan.
  * Mengarahkan 3 alur khusus:
    1. **Voice-to-Script:** Saat input berupa ide mentah/lisan, langsung rangkum menjadi usulan 3 opsi hook + body + CTA + rekomendasi pilar & tujuan, lalu tawarkan simpan ke `KontenKu` (memakai `[CHOICES:...]` atau langsung simpan jika pengguna eksplisit meminta simpan).
    2. **Bedah Screenshot Insight:** Saat pengguna melampirkan gambar insight TikTok Studio/IG Insights, baca metrik yang terlihat, hubungkan dengan item di `KontenKu` (cari via `search_archive` scope `konten` jika perlu), lalu rumuskan kesimpulan *Keep/Stop/Iterate* dan tawarkan simpan ke `learningNote`.
    3. **Guardrails & Voice Matching:** Mematuhi `guardrails` dan `brandTone` dari `ContentProfileEntity` serta gaya bahasa pengguna di Otak Digital.
* **Tool Calling, Tag Teks, & Pencarian Lokal:**
  * Tambah `manage_konten` di [`RemToolDefinitions`](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt) dan parser `[KONTEN:...]` di [`SseTagParser.kt`](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt) (`ADD_DRAFT`, `EDIT_DRAFT`, `SET_STATUS`, `SCHEDULE`, `ADD_HOOK`, `LOG_LEARNING`, `LOG_REVIEW`).
  * Tambah `[OPEN:kontenku]` dan handling di [`RemActionDispatcher.kt`](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemActionDispatcher.kt) (lengkap dengan `TargetResolution` anti-ambiguitas dan pemblokiran mutasi saat `isReadOnlyTemporary`).
  * Tambah scope `konten` di `LocalArchiveSearchEngine` (`[SEARCH:konten|...]`) menggunakan `ContentItemFtsEntity` + `HybridSearchScorer`.
* **In-App AI Client (`KontenKuAiClient`):**
  * Memanggil `DirectLlmClient` dengan kredensial `ApiKeyStore` (mengikuti pola `IdekuAiClient` / `DailyOsAiClient`) untuk tombol *3 Variasi Pembuka*, *Ubah ke Format Lain*, dan *Bantu Atur Jadwal*.

### C. Backup & Interaksi Lintas Modul
* **Backup ZIP v3 & Google Drive ([`EcosystemBackupRepository.kt`](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/backup/EcosystemBackupRepository.kt)):**
  * Tambah file `kontenku.json` ke arsip ZIP v3 (mendukung mode *Merge* dan *Replace*, serta aman saat mengimpor arsip lama yang belum memiliki `kontenku.json`).
* **Jembatan Ringan Lintas Modul:**
  * `IdeKu` $\rightarrow$ `KontenKu`: Tombol opsional pada item `IdeKu` (*Idea*) untuk menyalinnya menjadi draft awal di `KontenKu`.
  * `LinkKu` $\rightarrow$ `Bank Hook`: Tombol opsional pada tautan publik `LinkKu` untuk menyimpannya ke `ContentHookEntity`.
  * `KontenKu` $\rightarrow$ `Daily OS`: Aksi menjadwalkan pengingat upload yang membuat/memperbarui tugas di `DailyOsDao`.

---

## 5. Urutan Implementasi yang Disarankan
1. **Fase 1 — Fondasi Data & UI Inti:** `ContentProfileEntity`, `ContentItemEntity`, `ContentHookEntity`, `ContentItemFtsEntity`, `MIGRATION_20_21`, `KontenKuDao`, backup `kontenku.json`, serta 3 tab dasar (`Dapur Konten`, `Jadwal`, `Profil & Catatan`) di `AppsHubScreen`.
2. **Fase 2 — Integrasi Asisten Rem (Chat, Suara, & Vision):** Skill `kontenku-strategist`, `FocusDomain.KONTEN` di `RemPromptBuilder`, scope `konten` di `LocalArchiveSearchEngine`, aksi `manage_konten` / `[KONTEN:...]` (termasuk `LOG_LEARNING` & `LOG_REVIEW` untuk evaluasi *screenshot* via chat utama) di `SseTagParser` & `RemActionDispatcher`, serta *navigation handoff* **"Poles Bareng Rem"** ke `AsistenScreen`.
3. **Fase 3 — Fitur AI In-App & Lintas Modul:** `KontenKuAiClient` (*3 Variasi Pembuka*, *Repurpose*, *AI Schedule Planner*, saran *Pilar*), sinkron jadwal ke `Daily OS`, impor dari `IdeKu` & `LinkKu`, serta tombol pintas **"Evaluasi di Chat Rem"** pada kartu `PUBLISHED` di Tab 3.

---

## 6. Detail yang Diserahkan ke Implementer (*Left to the Builder*)
* Pemilihan hex warna spesifik `AppKontenKu` di `Color.kt` dan ikon Material di `AppsHubScreen`.
* Detail layout komponen kartu, chip filter, dan sheet editor di Jetpack Compose mengikuti gaya `IdekuScreen` / `DailyOsScreen`.
* Detail mekanisme *context seeding* pada *navigation handoff* ke `AsistenViewModel` (mis. membuat sesi baru berjudul konteks item atau menyisipkan pesan pembuka/konteks sistem ringan).
* Format prompt JSON internal di `KontenKuAiClient` (termasuk fallback parsing apabila model mengembalikan blok markdown) dan cakupan unit test (`Migration20To21Test`, `SseTagParserKontenTest`, `ToolCallMapperKontenTest`, `KontenKuHelpersTest`).
