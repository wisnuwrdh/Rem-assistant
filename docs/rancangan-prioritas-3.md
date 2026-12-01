# Rancangan Prioritas 3: Pengalaman Harian, Multimodal, & Kemandirian Suara Rem

> [!NOTE]
> Rancangan ini melanjutkan fondasi arsitektur dari Prioritas 1 & 2 (`domain/asisten/`, `ToolCallingModels`, `ChatSseClient`, `TtsAudioManager`, dan Room `v18` + FTS4) untuk menghadirkan lonjakan kegunaan langsung bagi pemakaian harian.

---

## Ringkasan Tujuan

| Paket | Fokus Utama | Dampak Langsung ke Pengguna |
| --- | --- | --- |
| **3A. Multimodal Input (Vision)** | Kirim foto struk, screenshot tugas, atau gambar dari Galeri/Kamera di chat | Foto struk langsung dicatat ke CuciMoney+, screenshot tugas masuk ke Daily OS, atau catatan visual ke Kronik/IdeKu |
| **3B. Tutup Celah Aksi Sub-App** | Aksi transfer CuciMoney+, edit/hapus LinkKu publik, & edit detail/jadwal Habit Daily OS | Tidak perlu pindah tab manual untuk transfer antar-dompet, merapikan bookmark LinkKu, atau mengubah jadwal hari habit |
| **3C. Audio Lokal & Mode Suara Lancar** | Fallback **Android `TextToSpeech` lokal** (offline/gratis) + lip-sync + opsi *voice auto-send* | Rem bisa membacakan jawaban bahasa Indonesia secara penuh & gratis tanpa Fish Audio API key, sekaligus hemat token `[JA]` |
| **3D. URL Reader Aman & Hardening** | Baca ringkasan halaman URL eksplisit (anti-SSRF), bersih-bersih `API_BASE_URL` legacy, & perluasan unit test | Rem bisa merangkum link/artikel sebelum disimpan ke LinkKu/IdeKu, kode lebih bersih, dan test coverage modul inti lengkap |

---

## Arsitektur Aliran Prioritas 3

```mermaid
flowchart LR
    UI["AsistenScreen\n(Galeri/Kamera + Voice Auto-Send)"] --> VM["AsistenViewModel\n(PendingAttachment & State)"]
    VM --> ORCH["RemChatOrchestrator"]
    ORCH -->|"Vision JSON (data:image/jpeg)"| LLM["OpenAI-Compatible LLM"]
    ORCH -->|"Tool Call / Tag"| DISP["RemActionDispatcher\n(+ Transfer Cuci, Edit LinkKu, Edit Habit)"]
    ORCH -->|"fetch_url_summary"| URL["LinkkuMetaClient\n(SSRF Guard + HTML Extract)"]
    ORCH -->|"Audio Output"| TTS["TtsAudioManager"]
    TTS -->|"Fish Audio / Clip"| EXO["ExoPlayer + RMS LipSync"]
    TTS -->|"Fallback Lokal Gratis"| ANDTTS["Android TextToSpeech\n(id-ID + Pulse LipSync)"]
```

---

## Paket 3A: Multimodal Input (Foto / Struk / Screenshot)

### 1. Database & Penyimpanan Lampiran (Room `v19`)
Saat ini [ChatMessageEntity.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/local/ChatMessageEntity.kt) hanya menyimpan teks (`content: String`).
- Tambah field `val attachmentsJson: String? = null` di `ChatMessageEntity` (menampung JSON daftar nama file gambar relatif di `filesDir/chat_attachments/`).
- Naikkan [AssistantDatabase.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/local/AssistantDatabase.kt) ke `version = 19` dengan `MIGRATION_18_19` (`ALTER TABLE chat_messages ADD COLUMN attachmentsJson TEXT`) — tabel FTS4 `chat_messages_fts` tidak perlu diubah karena hanya mengindeks kolom teks `content`.
- Kompres gambar di background (`Dispatchers.IO`) sebelum disimpan: skala sisi terpanjang maksimal `1280px`, JPEG quality `80`, dan batas **maksimal 2 gambar per pesan** agar penggunaan RAM, penyimpanan, dan ukuran payload API tetap efisien.
- Hapus file gambar terkait saat pesan/sesi/reset data dihapus di `AsistenViewModel`, serta dukung ekspor/impor opsional folder `assistant/attachments/` di `EcosystemBackupRepository` (ZIP v3).

### 2. Dukungan OpenAI Vision di `ChatSseClient`
Saat ini [ChatSseClient.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/network/ChatSseClient.kt) men-serialize `ChatTurnDto` dengan `content: String`.
- Untuk pesan teks biasa dan `DirectLlmClient`, payload **tetap string biasa** demi kompatibilitas maksimal semua endpoint OpenAI-compatible.
- Khusus saat ada pesan dengan lampiran gambar pada payload request `streamChat(...)`, build JSON request secara fleksibel dengan `content` berupa array OpenAI Vision:
  - `{"type": "text", "text": "..."}`
  - `{"type": "image_url", "image_url": {"url": "data:image/jpeg;base64,...", "detail": "auto"}}`
- Untuk riwayat pesan lama dalam percakapan yang sama (`history`), gambar lampiran cukup dikirim dalam base64 untuk turn aktif + maksimal 1 turn gambar terdekat di belakang agar tidak membengkakkan payload tiap putaran.
- Tambah deteksi error model non-vision (HTTP 400/422 dengan kata kunci `image_url`, `vision`, `multimodal`, `content must be a string`) agar `ChatStreamEvent.Error` menampilkan pesan yang jelas bahwa model aktif di Setelan belum mendukung gambar.

### 3. UI & Konteks Pintar di `AsistenScreen`
- Tambah ikon lampiran gambar di `ChatInputCapsule` ([AsistenScreen.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenScreen.kt)) dengan 2 aksi: **Galeri** (`ActivityResultContracts.PickMultipleVisualMedia(2)`) dan **Kamera** (`ActivityResultContracts.TakePicture` via `FileProvider`).
- Tampilkan *preview strip* dengan tombol hapus (`x`) sebelum dikirim, serta tampilkan *thumbnail* gambar di bubble pesan user (tap untuk *full-screen zoom preview*).
- Tambahkan petunjuk konteks di [RemPromptBuilder.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt) saat ada gambar: jika gambar berupa struk belanja, ekstrak nominal/judul/kategori dan panggil `manage_cucimoney` (`add`); jika berupa daftar tugas/jadwal, arahkan ke `manage_dailyos` (`add_todo` / `cal_add`).

---

## Paket 3B: Penutupan Celah Aksi Sub-App (Native Tools + Tag Fallback)

Menutup 3 aksi harian yang saat ini sudah tersedia di sub-app UI ([CuciMoneyModels.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/apps/cucimoney/CuciMoneyModels.kt), [LinkkuModels.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/apps/linkku/LinkkuModels.kt), [DailyOsModels.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsModels.kt)), namun belum bisa dijalankan dari chat Rem:

| Fitur Baru | Native Tool ([ToolCallingModels.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt)) | Fallback Tag ([SseTagParser.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt)) | Penanganan Keamanan & Ambiguitas |
| --- | --- | --- | --- |
| **Transfer Antar Akun CuciMoney+** | `manage_cucimoney` (`action="transfer"`, `account`, `to_account`, `amount`, `book`, `date`, `title`) | `[CUCI:TRANSFER\|nominal\|akun_asal\|akun_tujuan\|buku_ops\|catatan_ops]` | Tolak jika `akun_asal == akun_tujuan`; buat transaksi `transferPair` dan perbarui saldo dua akun secara atomik |
| **Edit & Hapus Bookmark LinkKu Publik** | `manage_linkku` (`action="add\|edit\|del"`, `target`, `url`, `title`, `note`, `category`, `tags`) | `[LINKKU:EDIT\|id_atau_query\|judul\|catatan\|kategori\|tag]` & `[LINKKU:DEL\|id_atau_query]` | Hanya memproses item `isPrivate == false` (bookmark privat ber-PIN tetap terisolasi total); pakai `TargetResolution` anti-ambiguitas |
| **Edit Detail & Jadwal Habit Daily OS** | `manage_dailyos` (`action="edit_habit"`, `target`, `title`, `category`, `icon`, `active_days`) | `[DAILYOS:EDIT_HABIT\|id_atau_query\|nama_baru\|kategori\|ikon\|hari_aktif_1_7]` | Validasi daftar hari aktif `1..7` (Senin–Minggu); pertahankan riwayat log & checklist existing; pakai `TargetResolution` |

---

## Paket 3C: Audio Lokal Gratis (`TextToSpeech`) & Mode Suara Lancar

Saat ini [TtsAudioManager.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt) hanya memanggil Fish Audio (membutuhkan `TTS_API_KEY`) atau memutar klip singkat bawaan (`assets/live2d/characters/rem/audio/`).

1. **Enum `TtsEngineMode` di Setelan AI & Suara:**
   - `AUTO` *(Default)*: Gunakan Fish Audio bila `TTS_API_KEY` terisi & berhasil; **otomatis fallback ke Android `TextToSpeech` lokal (`id-ID`)** bila API key kosong atau fetch gagal.
   - `FISH_AUDIO`: Hanya Fish Audio (bila gagal fallback ke klip karakter pendek).
   - `ANDROID_LOCAL`: Selalu pakai Android `TextToSpeech` bawaan perangkat (100% gratis, offline, berbahasa Indonesia).
   - `CLIPS_ONLY`: Hanya klip suara karakter pendek `.mp3` bawaan.
2. **Lip-Sync untuk Android `TextToSpeech` Lokal:**
   - Karena `android.speech.tts.TextToSpeech` tidak melewati `TeeAudioProcessor` ExoPlayer, hubungkan `UtteranceProgressListener` (`onStart`, `onRangeStart`, `onDone`, `onError`) untuk menggerakkan `_mouthLevel` dengan kurva buka-tutup lembut pada ~16–20 Hz selama ujaran aktif dan langsung `0f` saat selesai/dihentikan.
   - Gunakan mekanisme anti-bentrok `playbackGen` yang sama agar `stop()` / tombol **Stop** / mute menghentikan kedua engine secara konsisten.
3. **Hemat Token `[JA]...[/JA]` Lebih Lanjut:**
   - Kirim aturan `[JA]...[/JA]` di `RemPromptBuilder` & `ChatSseClient` **hanya jika `TtsEngineMode` yang aktif memang akan memakai Fish Audio (`FISH_AUDIO` atau `AUTO` saat `TTS_API_KEY` terisi)**. Jika mode `ANDROID_LOCAL` atau `CLIPS_ONLY` aktif, tag `[JA]` tidak diminta ke LLM sama sekali.
4. **Peningkatan [RemVoiceInputDialog.kt](file:///data/user/0/com.agy/files/Rem-assistant/android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/RemVoiceInputDialog.kt):**
   - Tambah saklar ringan *"Kirim otomatis setelah jeda"* di dialog input suara (dengan hitung mundur ~1.5 detik setelah hasil final STT agar pengguna tetap bisa membatalkan atau langsung lanjut kirim tanpa tap tombol kedua).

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

## Urutan Eksekusi yang Disarankan

1. **Tahap 1 (Paket 3B + Test):** Tambah aksi `CUCI:TRANSFER`, `LINKKU:EDIT/DEL`, `DAILYOS:EDIT_HABIT` beserta unit test-nya (0 perubahan skema DB).
2. **Tahap 2 (Paket 3C):** Integrasikan `TtsEngineMode` + Android `TextToSpeech` fallback + lip-sync pulse + opsi auto-send di dialog suara.
3. **Tahap 3 (Paket 3D):** Tambah `read_url` anti-SSRF di `LinkkuMetaClient` + tool `read_url`, proactive calendar alert opsional, dan cleanup `API_BASE_URL`.
4. **Tahap 4 (Paket 3A):** Naikkan Room `v19` (`attachmentsJson`), kompresi lampiran lokal, OpenAI Vision encoder di `ChatSseClient`, dan UI Galeri/Kamera di `AsistenScreen`.

---

## Keputusan Desain Sebelum Eksekusi

1. **Default `TtsEngineMode`:** Apakah mode default diinginkan **`AUTO`** (memakai Fish Audio bila ada key, dan otomatis fallback ke Android `TextToSpeech` lokal gratis bila key kosong), atau tetap **`FISH_AUDIO`** saja (Android TTS opt-in di Setelan)?
2. **Cleanup `API_BASE_URL`:** Apakah `BuildConfig.API_BASE_URL` dan parameter `baseUrl` legacy pada 7 network client mau sekalian dihapus di Paket 3D?
3. **Ruang Lingkup Implementasi:** Apakah semua paket (**3A + 3B + 3C + 3D**) dikerjakan langsung bertahap sesuai urutan di atas, atau ingin fokus paket tertentu dulu (mis. **3B + 3C** dulu)?
