# Rancangan Prioritas 3: Pengalaman Harian, Multimodal, & Kemandirian Suara Rem

> [!NOTE]
> Rancangan ini melanjutkan fondasi arsitektur dari Prioritas 1 & 2 (`domain/asisten/`, `ToolCallingModels`, `ChatSseClient`, `TtsAudioManager`, dan Room `v18` + FTS4) untuk menghadirkan lonjakan kegunaan langsung bagi pemakaian harian.

---

## Ringkasan Tujuan

| Paket | Fokus Utama | Dampak Langsung ke Pengguna | Status |
| --- | --- | --- | --- |
| **3A. Multimodal Input (Vision)** | Kirim foto struk, screenshot tugas, atau gambar dari Galeri/Kamera di chat + slot opsional Model Vision di Setelan | Foto struk langsung dicatat ke CuciMoney+, screenshot tugas masuk ke Daily OS, atau catatan visual ke Kronik/IdeKu sambil menjaga model teks utama tetap hemat | ✅ Selesai (Tahap 4) |
| **3B. Tutup Celah Aksi Sub-App** | Aksi transfer CuciMoney+, edit/hapus LinkKu publik, & edit detail/jadwal Habit Daily OS | Tidak perlu pindah tab manual untuk transfer antar-dompet, merapikan bookmark LinkKu, atau mengubah jadwal hari habit | ✅ Selesai (Tahap 1) |
| **3C. Audio Lokal & Mode Suara Lancar** | **Supertonic 3 ONNX** (impor ZIP/folder eksternal, tanpa bundle APK) + fallback **Android `TextToSpeech` (`id-ID`)** + opsi *voice auto-send* | Rem bisa berbicara **full Bahasa Indonesia** secara gratis & offline (tetap mempertahankan Fish Audio & klip bawaan) + lip-sync asli via ExoPlayer | ✅ Selesai (Tahap 2) |
| **3D. URL Reader Aman & Hardening** | Baca ringkasan halaman URL eksplisit (anti-SSRF), bersih-bersih `API_BASE_URL` legacy, & perluasan unit test | Rem bisa merangkum link/artikel sebelum disimpan ke LinkKu/IdeKu, kode lebih bersih, dan test coverage modul inti lengkap | ✅ Selesai (Tahap 3) |
| **3E. Mode Telepon Rem (Call Mode)** | UI panggilan ala WA (foto Rem + pulse RMS), lepas WebView Live2D sementara, & loop suara hands-free via Supertonic 3 | Ngobrol langsung tanpa batas biaya TTS online, hemat ratusan MB RAM karena Live2D & Supertonic bergantian aktif, dan tombol `Call`/`Send` dinamis | ✅ Selesai (Tahap 5) |

---

## Arsitektur Aliran Prioritas 3

```mermaid
flowchart LR
    UI["AsistenScreen\n(+ Lampiran 3A + Tombol Call/Send)"] --> VM["AsistenViewModel\n(PendingAttachment & Call State)"]
    UI -->|"Masuk Call Mode\n(WebView Live2D Off)"| CALL["RemCallScreen\n(Foto Rem + RMS Pulse + Hands-Free Loop)"]
    CALL --> VM
    VM --> ORCH["RemChatOrchestrator"]
    ORCH -->|"Vision JSON (data:image/jpeg)"| LLM["OpenAI-Compatible LLM"]
    ORCH -->|"Tool Call / Tag"| DISP["RemActionDispatcher\n(+ Transfer Cuci, Edit LinkKu, Edit Habit)"]
    ORCH -->|"fetch_url_summary"| URL["LinkkuMetaClient\n(SSRF Guard + HTML Extract)"]
    ORCH -->|"Audio Output"| TTS["TtsAudioManager"]
    TTS -->|"Fish Audio / Clip"| EXO["ExoPlayer + RMS LipSync"]
    TTS -->|"Supertonic 3 ONNX (WAV 44.1kHz)"| EXO
    TTS -->|"Fallback 0 MB"| ANDTTS["Android TextToSpeech\n(id-ID + Pulse LipSync)"]
```

---

## Paket 3A: Multimodal Input (Foto / Struk / Screenshot) — ✅ Selesai (Tahap 4)

### 1. Database & Penyimpanan Lampiran (Room `v19`)
Saat ini [ChatMessageEntity.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/local/ChatMessageEntity.kt) menyimpan teks (`content: String`) serta lampiran (`attachmentsJson: String?`).
- Tambah field `val attachmentsJson: String? = null` di `ChatMessageEntity` (menampung JSON daftar nama file gambar relatif di `filesDir/chat_attachments/`).
- Naikkan [AssistantDatabase.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/local/AssistantDatabase.kt) ke `version = 19` dengan `MIGRATION_18_19` (`ALTER TABLE chat_messages ADD COLUMN attachmentsJson TEXT`) — tabel FTS4 `chat_messages_fts` tidak perlu diubah karena hanya mengindeks kolom teks `content`.
- Kompres gambar di background (`Dispatchers.IO`) lewat [ChatAttachmentStorage.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/local/ChatAttachmentStorage.kt): skala sisi terpanjang maksimal `1280px`, JPEG quality `80`, koreksi orientasi EXIF, dan batas **maksimal 2 gambar per pesan** agar penggunaan RAM, penyimpanan, dan ukuran payload API tetap efisien.
- Hapus file gambar terkait saat pesan/sesi/reset data dihapus di `AsistenViewModel`, serta dukung ekspor/impor opsional folder `assistant/attachments/` di `EcosystemBackupRepository` (ZIP v3).

### 2. Dukungan OpenAI Vision di `ChatSseClient` & Model Vision Opsional
Saat ini [ChatSseClient.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/network/ChatSseClient.kt) men-serialize `ChatTurnDto` dengan `content: String` secara default.
- Untuk pesan teks biasa dan `DirectLlmClient`, payload **tetap string biasa** demi kompatibilitas maksimal semua endpoint OpenAI-compatible.
- Khusus saat ada pesan dengan lampiran gambar pada payload request `streamChat(...)`, [VisionPayloadHelper.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/network/VisionPayloadHelper.kt) membentuk JSON request dengan `content` berupa array OpenAI Vision:
  - `{"type": "text", "text": "..."}`
  - `{"type": "image_url", "image_url": {"url": "data:image/jpeg;base64,...", "detail": "auto"}}`
- Untuk riwayat pesan lama dalam percakapan yang sama (`history`), gambar lampiran cukup dikirim dalam base64 untuk turn aktif + maksimal 1 turn gambar terdekat di belakang agar tidak membengkakkan payload tiap putaran.
- Tambah slot opsional **Model Vision**, **Base URL Vision**, & **API Key Vision** di [ApiKeyStore.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/local/ApiKeyStore.kt) / [SetelanScreen.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt) (`DirectLlmClient.resolveVisionConfig()`): chat teks biasa tetap memakai Model Utama yang hemat, dan hanya pesan bergambar yang dialihkan ke Model Vision (jika diisi).
- Tambah deteksi error model non-vision (HTTP 400/422 dengan kata kunci `image_url`, `vision`, `multimodal`, `content must be a string`) agar `ChatStreamEvent.Error` menampilkan pesan yang jelas bahwa model aktif di Setelan belum mendukung gambar.

### 3. UI & Konteks Pintar di `AsistenScreen`
- Tambah tombol **`+`** di sisi kiri `ChatInputCapsule` ([AsistenScreen.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenScreen.kt)) untuk membuka menu lampiran dengan 2 aksi: **Galeri** (`ActivityResultContracts.PickMultipleVisualMedia(2)`) dan **Kamera** (`ActivityResultContracts.TakePicture` via `FileProvider`).
- Tampilkan *preview strip* dengan tombol hapus (`x`) sebelum dikirim, serta tampilkan *thumbnail* gambar di bubble pesan user (tap untuk *full-screen zoom preview*).
- Tambahkan petunjuk konteks di [RemPromptBuilder.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt) saat ada gambar: jika gambar berupa struk belanja, ekstrak nominal/judul/kategori dan panggil `manage_cucimoney` (`add`); jika berupa daftar tugas/jadwal, arahkan ke `manage_dailyos` (`add_todo` / `cal_add`).

---

## Paket 3B: Penutupan Celah Aksi Sub-App (Native Tools + Tag Fallback) — ✅ Selesai (Tahap 1)

Menutup 3 aksi harian yang saat ini sudah tersedia di sub-app UI ([CuciMoneyModels.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyModels.kt), [LinkkuModels.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/apps/linkku/LinkkuModels.kt), [DailyOsModels.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsModels.kt)), namun belum bisa dijalankan dari chat Rem:

| Fitur Baru | Native Tool ([ToolCallingModels.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt)) | Fallback Tag ([SseTagParser.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt)) | Penanganan Keamanan & Ambiguitas |
| --- | --- | --- | --- |
| **Transfer Antar Akun CuciMoney+** | `manage_cucimoney` (`action="transfer"`, `account`, `to_account`, `amount`, `book`, `date`, `title`) | `[CUCI:TRANSFER\|nominal\|akun_asal\|akun_tujuan\|buku_ops\|catatan_ops]` | Tolak jika `akun_asal == akun_tujuan`; buat transaksi `transferPair` dan perbarui saldo dua akun secara atomik |
| **Edit & Hapus Bookmark LinkKu Publik** | `manage_linkku` (`action="add\|edit\|del"`, `target`, `url`, `title`, `note`, `category`, `tags`) | `[LINKKU:EDIT\|id_atau_query\|judul\|catatan\|kategori\|tag]` & `[LINKKU:DEL\|id_atau_query]` | Hanya memproses item `isPrivate == false` (bookmark privat ber-PIN tetap terisolasi total); pakai `TargetResolution` anti-ambiguitas |
| **Edit Detail & Jadwal Habit Daily OS** | `manage_dailyos` (`action="edit_habit"`, `target`, `title`, `category`, `icon`, `active_days`) | `[DAILYOS:EDIT_HABIT\|id_atau_query\|nama_baru\|kategori\|ikon\|hari_aktif_1_7]` | Validasi daftar hari aktif `1..7` (Senin–Minggu); pertahankan riwayat log & checklist existing; pakai `TargetResolution` |

---

## Paket 3C: Audio Lokal (`Supertonic 3 ONNX` & `TextToSpeech`), Bahasa Indonesia Penuh, & Mode Suara Lancar — ✅ Selesai (Tahap 2: 2A + 2B)

Saat ini [TtsAudioManager.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt) hanya memanggil Fish Audio (membutuhkan `TTS_API_KEY`) atau memutar klip singkat bawaan (`assets/live2d/characters/rem/audio/`). Paket 3C memperluas opsi lokal **tanpa menghapus** Fish Audio maupun klip audio bawaan yang sudah ada.

1. **Enum `TtsEngineMode` di Setelan AI & Suara:**
   - `AUTO` *(Default)*: Urutan fallback cerdas: **Fish Audio** (jika `TTS_API_KEY` terisi & berhasil) → **Supertonic 3 lokal** (jika model sudah diimpor) → **Android `TextToSpeech` lokal (`id-ID`)** → **klip suara bawaan**.
   - `SUPERTONIC_LOCAL`: Selalu pakai **Supertonic 3 ONNX** lokal (`lang="id"` / `"na"`, 44.1kHz WAV, gratis & offline; fallback ke Android TTS / klip jika model belum terpasang).
   - `ANDROID_LOCAL`: Selalu pakai Android `TextToSpeech` bawaan perangkat (`id-ID`, 100% gratis, offline, 0 MB download/RAM tambahan di proses app).
   - `FISH_AUDIO`: Hanya Fish Audio online (bila gagal fallback ke klip karakter pendek).
   - `CLIPS_ONLY`: Hanya klip suara karakter pendek `.mp3` bawaan (`assets/live2d/characters/rem/audio/`).
2. **Integrasi Supertonic 3 ONNX (Impor Model Eksternal — Tanpa Bundle APK):**
   - **APK tetap ramping:** Hanya menyertakan `onnxruntime-android`; file bobot ONNX, config, dan `voice_styles` **tidak** dibundel di dalam APK.
   - **Impor dari Browser/Penyimpanan:** Di Setelan AI & Suara disediakan tombol **"Impor Model Supertonic (ZIP / Folder)"** (`OpenDocument` / `OpenDocumentTree`) untuk memilih model yang diunduh pengguna lewat browser, memverifikasi kelengkapan aset ONNX, lalu menyalinnya ke `filesDir/tts_models/supertonic3/` (beserta opsi pilih preset suara seperti `F1`–`F5` dan tombol hapus model).
   - **Manajemen RAM & Anti-Lag (Target perangkat menengah, mis. Helio G99 / RAM 8 GB):**
     - **Lazy Load + Auto-Unload:** Session ONNX hanya dimuat saat mulai berbicara dan otomatis dilepas (`close()`) setelah idle beberapa menit atau saat `onTrimMemory`/background.
     - **Background Thread & Batas Core:** Inferensi berjalan di `Dispatchers.Default` dengan pembatasan `intraOpNumThreads` (2–4 thread) agar UI Compose & WebView Live2D tetap mulus.
     - **Normalisasi Teks Indonesia Sebelum TTS:** Pembersih teks ringan khusus sebelum masuk ke ONNX / Android TTS agar format dari CuciMoney+ & Daily OS (`"Rp 25.000"`, `"14:30"`, `"75%"`, karakter sisa Markdown) diubah menjadi bentuk lisan bahasa Indonesia yang wajar dibaca (mis. `"25 ribu rupiah"`, `"jam 14 lewat 30"`, `"75 persen"`).
     - **Sintesis Antrean per Kalimat:** Jawaban panjang dipecah per kalimat; kalimat ke-1 langsung menghasilkan WAV 44.1kHz dan diputar di `ExoPlayer` sementara kalimat ke-2 disintesis di latar belakang, sehingga suara cepat keluar dan **`TeeAudioProcessor` (`rmsSink`) tetap memberi lip-sync RMS asli**.
3. **Lip-Sync untuk Android `TextToSpeech` Lokal:**
   - Karena `android.speech.tts.TextToSpeech` tidak melewati `TeeAudioProcessor` ExoPlayer, hubungkan `UtteranceProgressListener` (`onStart`, `onRangeStart`, `onDone`, `onError`) untuk menggerakkan `_mouthLevel` dengan kurva buka-tutup lembut pada ~16–20 Hz selama ujaran aktif dan langsung `0f` saat selesai/dihentikan.
   - Gunakan mekanisme anti-bentrok `playbackGen` yang sama agar `stop()` / tombol **Stop** / mute menghentikan semua engine secara konsisten.
4. **Mode Full Bahasa Indonesia & Hemat Token `[JA]...[/JA]`:**
   - Rem berbicara **full Bahasa Indonesia** secara default pada mode lokal (`SUPERTONIC_LOCAL`, `ANDROID_LOCAL`, `CLIPS_ONLY`, atau `AUTO` tanpa `TTS_API_KEY`).
   - Kirim aturan terjemahan `[JA]...[/JA]` di `RemPromptBuilder` & `ChatSseClient` **hanya jika `TtsEngineMode` aktif memakai Fish Audio** (`FISH_AUDIO` atau `AUTO` saat `TTS_API_KEY` terisi), sehingga token lebih hemat dan respons Indonesia tetap natural.
5. **Peningkatan [RemVoiceInputDialog.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/RemVoiceInputDialog.kt):**
   - Tambah saklar ringan *"Kirim otomatis setelah jeda"* di dialog input suara (dengan hitung mundur ~1.5 detik setelah hasil final STT agar pengguna tetap bisa membatalkan atau langsung lanjut kirim tanpa tap tombol kedua).
6. **Klip Suara Bahasa Indonesia (Opsional Pasca-Uji Supertonic 3):**
   - Klip audio karakter bawaan yang sudah ada (`assets/live2d/characters/rem/audio/`) tetap dipertahankan tanpa dihapus.
   - Penyiapan set klip reaksi Bahasa Indonesia tambahan (mis. subfolder `audio/id/` untuk sapaan/sentuh Live2D/konfirmasi singkat) bersifat **opsional dan ditunda setelah implementasi Supertonic 3 selesai**, agar suara yang cocok bisa diuji dan dipilih terlebih dahulu sebelum dibundel ke dalam aplikasi.

---

## Paket 3D: URL Reader Aman, Proactive Calendar, Cleanup, & Test

1. **URL Reader Eksplisit (Opt-In) di [LinkkuMetaClient.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/network/LinkkuMetaClient.kt):**
   - Tambah `fetchReadableSummary(rawUrl: String): LinkkuPageSummary` (hanya skema `http`/`https`, **blokir host lokal/private IP** `localhost`, `127.*`, `10.*`, `172.16-31.*`, `192.168.*`, `169.254.*`, `.local` melalui `InetAddress` check sebelum koneksi untuk mencegah SSRF).
   - Ambil HTML maksimal 200 KB, ekstrak judul, `meta description`, dan teks bersih paragraf/artikel hingga `3.000` karakter.
   - Tambahkan fungsi tool `read_url` di `ToolCallingModels` & scope `url` di `LocalArchiveSearchEngine` (`[SEARCH:url|https://...]`) agar Rem bisa merangkum link yang dibagikan pengguna lalu menawarkan simpan ke **LinkKu** / **IdeKu**.
2. **Peningkatan Ringan Proaktif (0-Token):**
   - Tambah opsi ringkas di [ProactiveEvaluator.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/notifications/ProactiveEvaluator.kt) & [ProactiveCheckWorker.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/notifications/ProactiveCheckWorker.kt) untuk menyertakan jadwal kalender hari ini (hanya jika izin `READ_CALENDAR` sudah diberikan), tetap dibatasi `dailyCap = 2` dan *quiet hours*.
3. **Cleanup Legacy & Test Coverage:**
   - Hapus parameter `@Suppress("unused") private val baseUrl: String = BuildConfig.API_BASE_URL` di 7 client (`ChatSseClient`, `DirectLlmClient` check, `TtsAudioManager`, `MemoryClient`, `KronikMoodClient`, `IdekuAiClient`, `DailyOsAiClient`, `LinkkuMetaClient`) serta `API_BASE_URL` di `android/app/build.gradle.kts` (kecuali jika masih dipakai CI script eksternal).
   - Tambah unit test untuk: `CuciMoney` kalkulasi saldo & transfer pair, `LinkkuCrypto` encrypt/decrypt, `UrlSafetyFilter` anti-SSRF & ekstraksi teks HTML, serta `SseTagParser` + `ToolCallMapper` untuk `TRANSFER`, `LINKKU:EDIT/DEL`, dan `DAILYOS:EDIT_HABIT`.

---

## Paket 3E: Mode Telepon Rem (*Hands-Free Call Mode* ala Panggilan WA)

Menghadirkan pengalaman ngobrol suara langsung yang hemat biaya & sangat ringan di perangkat (memanfaatkan **TTS lokal Supertonic 3 / Android TTS** dari Paket 3C tanpa tagihan TTS online).

1. **Tombol Aksi Dinamis `Call` / `Send` / `Stop` di `ChatInputCapsule` ([AsistenScreen.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenScreen.kt)):**
   - Susunan kapsul input: tombol **`+`** di kiri (lampiran 3A), kotak ketik di tengah, tombol **Mikrofon** (dictation ke teks), dan tombol aksi utama di ujung kanan.
   - **Saat kotak chat kosong** (tidak ada teks & tidak ada lampiran gambar, serta tidak `isThinking`): tombol ujung kanan tampil sebagai **Tombol Call** (ikon gelombang suara / telepon) untuk masuk ke *Call Mode*.
   - **Saat ada teks di kotak chat** *(atau ada lampiran gambar)*: tombol Call menghilang dan berganti menjadi **Tombol Kirim**.
   - **Saat `isThinking`:** tetap menjadi tombol **Stop**.
2. **UI Panggilan ala WhatsApp (`RemCallScreen`):**
   - Menampilkan **foto/avatar Rem statis** di tengah layar dengan *glow ring / pulse* ringan yang mengikuti `_mouthLevel` (beban CPU/GPU nyaris 0%), status (*Mendengarkan… / Berpikir… / Berbicara…*), timer durasi panggilan, serta tombol kontrol: **Mute Mic**, **Speaker / Earpiece**, **Tap untuk Menyela (*Barge-in*)**, dan **Akhiri Panggilan (Merah)**.
3. **Arsitektur Tukar-Memori (*Zero Overlap* WebView Live2D ↔ Supertonic 3):**
   - **Saat masuk *Call Mode*:** WebView Live2D (`WebViewLive2DStageController`) dilepas/dihancurkan sementara sehingga ~150–300 MB RAM WebGL & beban render GPU/CPU langsung bebas. Selama telepon aktif, session ONNX Supertonic 3 dipertahankan hangat di RAM agar jeda antar kalimat minimal (0 ms *cold start*).
   - **Saat tekan *End Call*:** Session ONNX Supertonic 3 langsung di-`close()`, lalu WebView Live2D dimuat kembali ke tampilan chat normal.
4. **Loop Ngobrol *Hands-Free* & Streaming per Kalimat:**
   - Siklus otomatis: **Android `SpeechRecognizer` dengar & *auto-send*** → **SSE LLM *stream* dipecah per kalimat** → **antrean WAV Supertonic 3 / Android TTS** → **mic otomatis aktif kembali setelah audio selesai**.
   - **Proteksi Gema & `AudioFocus` (`AudioManager`):** Atur mode audio sistem (`MODE_IN_COMMUNICATION` + toggle *Speaker / Earpiece*) dengan `AudioFocus` yang rapi selama panggilan berlangsung. Selama Rem berbicara lewat speaker, `SpeechRecognizer` di-pause dan diberi **jeda transisi ~200–300 ms setelah audio berhenti** sebelum mikrofon menyala lagi agar gema speaker ruangan tidak ikut tertangkap sebagai input teks (tetap mendukung tombol *Barge-in* untuk memotong bicara Rem kapan saja).

---

## Urutan Eksekusi yang Disarankan

> [!IMPORTANT]
> **Tahap 1 (Paket 3B)**, **Tahap 2 (Paket 3C)**, **Tahap 3 (Paket 3D)**, **Tahap 4 (Paket 3A)**, dan **Tahap 5 (Paket 3E)** sudah selesai diimplementasikan di kode & unit test, namun **belum dikompilasi/dijalankan** secara lokal karena perangkat tidak memiliki JDK/Gradle (verifikasi build & test dilakukan via GitHub Actions / Android Studio).

- [x] **1. Tahap 1 (Paket 3B + Test):** Tambah aksi `CUCI:TRANSFER`, `LINKKU:EDIT/DEL`, `DAILYOS:EDIT_HABIT` beserta unit test-nya (0 perubahan skema DB).
- [x] **2. Tahap 2 (Paket 3C — 2A + 2B):**
  - [x] **2A (Fondasi & Audio Ringan):** Integrasikan `TtsEngineMode`, mode full Bahasa Indonesia (hemat `[JA]`), Android `TextToSpeech` fallback + lip-sync pulse, serta opsi *voice auto-send* di dialog suara.
  - [x] **2B (Supertonic 3 ONNX):** Tambah `onnxruntime-android`, impor model eksternal (ZIP/folder ke `filesDir/tts_models/supertonic3/`), pemilih preset suara, lazy load/auto-unload, dan sintesis antrean per kalimat ke `ExoPlayer`.
- [x] **3. Tahap 3 (Paket 3D):** Tambah `read_url` anti-SSRF di `LinkkuMetaClient` + tool `read_url`, proactive calendar alert opsional, dan cleanup `API_BASE_URL`.
- [x] **4. Tahap 4 (Paket 3A):** Naikkan Room `v19` (`attachmentsJson`), kompresi lampiran lokal, OpenAI Vision encoder di `ChatSseClient`, slot opsional Model Vision di Setelan, dan tombol `+` (Galeri/Kamera) di `AsistenScreen`.
- [x] **5. Tahap 5 (Paket 3E):** Implementasikan tombol dinamis `Call`/`Send`, UI panggilan ala WA (`RemCallScreen`), tukar-memori WebView Live2D ↔ Supertonic 3, dan loop suara *hands-free* berbasis SSE per kalimat.

---

## Keputusan Desain Sebelum Eksekusi

1. **Strategi Paket 3C (`TtsEngineMode`):** Mode default **`AUTO`** (`Fish Audio -> Supertonic 3 -> Android TTS -> Klip`), dan dieksekusi langsung **2A + 2B sekaligus** *(Selesai)*.
2. **Cleanup `API_BASE_URL`:** `BuildConfig.API_BASE_URL` dan parameter `baseUrl` legacy pada 7 network client dihapus di Paket 3D *(Selesai)*.
3. **Ruang Lingkup Implementasi:** Seluruh Tahap 1–5 (Paket 3A–3E) selesai diimplementasikan.
