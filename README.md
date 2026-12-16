# EcosystemKu — Rem Assistant (Android)

**EcosystemKu (Rem Assistant)** adalah aplikasi **Android Native** berbasis karakter **Live2D (Cubism 4 — Rem)** yang terintegrasi penuh dengan **7 modul produktivitas & utilitas lokal**: **Daily OS**, **CuciMoney+**, **IdeKu**, **Kronik**, **LinkKu**, **KontenKu**, dan **Hesych**.

Repositori ini difokuskan **100% pada aplikasi Android (`android/`)**:
* **Android Native App (`android/`):** Kotlin + Jetpack Compose + Material 3 + Room SQLite (v22 + FTS4) + WebView Live2D + ExoPlayer (Media3) — berjalan **100% standalone (BYOK / Bring Your Own Key)** langsung dari perangkat ke penyedia LLM & TTS.

---

## Daftar Isi
- [Arsitektur Sistem](#arsitektur-sistem)
- [1. Asisten Virtual Rem & Pipeline Konteks](#1-asisten-virtual-rem--pipeline-konteks)
- [2. Live2D Stage, Lip-Sync, & Sistem Audio Anti-Bentrok](#2-live2d-stage-lip-sync--sistem-audio-anti-bentrok)
- [3. Protokol Tag Chat Rem](#3-protokol-tag-chat-rem)
- [4. Ekosistem Sub-App Terintegrasi & Setelan](#4-ekosistem-sub-app-terintegrasi--setelan)
- [5. Skema Database Android (Room v22 + FTS4)](#5-skema-database-android-room-v22--fts4)
- [6. Struktur Proyek](#6-struktur-proyek)
- [7. Tech Stack, Build APK, & CI/CD](#7-tech-stack-build-apk--cicd)
- [8. Status Saat Ini & Arah Pengembangan Lanjutan](#8-status-saat-ini--arah-pengembangan-lanjutan)

---

## Arsitektur Sistem

Aplikasi Android bersifat **standalone** dan berkomunikasi langsung dengan endpoint API pilihan pengguna tanpa server perantara:

```mermaid
flowchart LR
    subgraph Android["Android Native (Standalone BYOK)"]
        UI["Jetpack Compose UI\n(Asisten · Apps · Setelan · Otak Digital)"]
        VM["AsistenViewModel\n(State, Sessions, Sub-Apps)"]
        ORCH["domain/asisten Pipeline\n(Orchestrator · PromptBuilder · SearchEngine · ActionDispatcher)"]
        DB[("Room SQLite v22\n28 Entities + 7 FTS4 Virtual Tables")]
        KS["ApiKeyStore\n(Android Keystore AES-256-GCM)"]
        WV["WebView Live2D\n(stage.html + stage.js + Cubism 4)"]
        EXO["TtsAudioManager\n(ExoPlayer + TeeAudioProcessor RMS)"]
        DEV["AndroidDeviceBridge\n(Alarm, Timer, Calendar, Battery, Location)"]
        UI <--> VM
        VM <--> ORCH
        ORCH <--> DB
        ORCH --> KS
        VM <--> WV
        ORCH <--> EXO
        ORCH <--> DEV
        EXO -->|mouthLevel RMS| WV
    end

    LLM["OpenAI-Compatible LLM API\n(/chat/completions SSE, Tools & Non-Stream)"]
    EL["ElevenLabs Cloud TTS API\n(https://api.elevenlabs.io/v1, id)"]
    FISH["Fish Audio TTS API\n(https://api.fish.audio/v1/tts)"]
    WEB["Target URLs\n(LinkKu Meta & Opt-In URL Reader)"]

    ORCH -->|ChatSseClient / DirectLlmClient| LLM
    EXO -->|Direct MP3 Stream TTS| EL
    EXO -->|Direct MP3 TTS| FISH
    ORCH -->|LinkkuMetaClient + UrlSafetyFilter| WEB
```

### Prinsip Desain Kunci
* **Bring Your Own Key (BYOK), Zero Hardcoded Secrets:** Tidak ada API key bawaan di repositori. Konfigurasi LLM & TTS disimpan terenkripsi **AES-256-GCM** di `AndroidKeyStore` (`ApiKeyStore.kt`).
* **Koneksi Langsung Tanpa Proxy Server:** Semua client jaringan Android (`ChatSseClient`, `DirectLlmClient`, `TtsAudioManager`, `MemoryClient`, `KronikMoodClient`, `IdekuAiClient`, `DailyOsAiClient`, `KontenKuAiClient`, `LinkkuMetaClient`) berkomunikasi langsung ke endpoint tujuan (parameter legacy `API_BASE_URL` telah dibersihkan).
* **WebView Khusus Stage Live2D:** Seluruh UI aplikasi memakai Jetpack Compose; WebView hanya dipakai transparan di layer stage untuk merender aset `android/app/src/main/assets/live2d/`.
* **Local-First & Portable:** Seluruh data obrolan, memori, dan modul produktivitas (termasuk **KontenKu** dan **Hesych**) tersimpan lokal di SQLite dan dapat di-export/import sebagai **Ecosystem ZIP v3** (termasuk enkripsi privat LinkKu berbasis PIN & backup KontenKu `kontenku.json`).

---

## 1. Asisten Virtual Rem & Pipeline Konteks

Pipeline AI dipisahkan dari `AsistenViewModel` ke paket [`domain/asisten/`](android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/) (`RemChatOrchestrator`, `RemPromptBuilder`, `LocalArchiveSearchEngine`, `RemActionDispatcher`):

### A. Penyusunan Prompt Selektif (`RemPromptBuilder`)
Sebelum memanggil LLM, klien menyusun konteks nyata secara adaptif dengan budgeting selektif:
1. **Persona Dasar & Rule TTS Kondisional:** Aturan karakter Rem (`"Tuan"`, teks biasa tanpa Markdown/`—`), plus aturan `[JA]...[/JA]` yang **hanya disuntikkan saat TTS tidak dibisukan dan mode `TtsEngineMode` aktif memakai Fish Audio** (`FISH_AUDIO`, atau `AUTO` saat `TTS_API_KEY` terisi dan ElevenLabs tidak aktif), sehingga **ElevenLabs** maupun mode lokal berbahasa Indonesia langsung tanpa menghasilkan teks `[JA]`. Mode **Tag Teks** vs addendum singkat **Native Tool Calling** disuntikkan sesuai `ToolCallMode` aktif.
2. **Konteks Waktu Lokal & Jeda Pesan:** Hari, tanggal, jam perangkat, kategori waktu (`pagi`/`siang`/`sore`/`malam`), serta durasi jeda sejak pesan user terakhir (`formatElapsedGapId`), sehingga Rem sadar jeda antar chat.
3. **Lapisan Memori 4-Tingkat + Knowledge Graph ("Otak Digital"):**
   * **Ringkasan Memori Naratif (`MemoryProfileData`):** Profil terstruktur per bagian yang disintesis di latar belakang oleh `MemoryClient`, serta dapat diedit/ditambah/dihapus manual (dilindungi flag `manuallyEdited` agar pembaruan otomatis tidak menimpa editan user).
   * **Personal Knowledge Graph ("Otak Digital" — `kg_nodes` & `kg_edges`):** Peta graf relasional berbobot (`SELF`, `NILAI`, `POLA_PIKIR`, `KEBIASAAN`, `TUJUAN`, `EMOSI_PEMICU`, `KEPUTUSAN`, `MINAT`, `ORANG`, `KONTEKS`) beserta relasi policy/kausal (`MENYEBABKAN`, `BERTENTANGAN`, `MEMOTIVASI`, `CONTOH_DARI`, `MENGGANTIKAN`). Sistem mengambil hingga 14 relasi **aktif** paling relevan ke prompt setiap giliran (`queryContextForMessage` yang memanfaatkan FTS4 `kg_nodes_fts` + ekspansi sinonim Indonesia), menyimpan metadata sumber (`sourceType`, `sourceRef`), tanggal dibuat/konfirmasi (`firstSeenAt`, `lastConfirmedAt`), `confidence`, `validationState`, dan status `active`/`deprecated`/`compacted`. Saat fakta serupa ditegaskan ulang, sistem memperkuat `confidence` dan `lastConfirmedAt` lewat pencocokan semantik (`findSimilarActiveNode` + fallback character-trigram Dice) tanpa membuat simpul duplikat; simpul `deprecated` berusia >90 hari dapat dipadatkan berkala menjadi ringkasan riwayat (`compactOldDeprecatedNodes`) dengan **tetap menjaga simpul `SELF` dan `NILAI` secara utuh**.
   * **Memori Fakta Teratas (`user_memories`):** Hingga 20 fakta personal aktif (`identitas`, `preferensi`, `kebiasaan`, `tujuan`, `catatan`), dengan pelacakan riwayat perubahan dan deprikasi.
   * **Ringkasan Sesi Lalu (`conversation_summaries`):** 3 ringkasan sesi terdahulu.
   * **Rolling Context Compaction (`rollingSummary` di `chat_sessions`):** Saat pesan dalam satu sesi melebihi 10 pesan, pesan lama dipadatkan secara inkremental agar percakapan panjang tetap nyambung tanpa membengkakkan token.
4. **Progressive Disclosure Keahlian & Referensi (`RemSkillRegistry` + `SkillReferenceRetriever`):** Jika `skillsEnabled` aktif, `RemSkillSelector.selectSkillsProgressive` menyuntikkan katalog Layer 1 yang ringkas (`id`, judul, deskripsi ~1.200 karakter), mendukung 3 sumber skill (`assets/skills/` termasuk `kontenku-strategist` & `rem-skill-architect`, folder eksternal HP via `OpenDocumentTree`, dan `filesDir/skills/`), dan hanya mempramuatkan skill Layer 2 saat sesi terpandu UI, **pin manual (`+ Skill`)**, permintaan eksplisit pengguna, atau skill aktif sesi yang belum meluruh (*auto-decay* setelah 2 giliran topik umum atau saat berpindah domain modul). Untuk kebutuhan lain, Rem mengaktifkan skill secara *on-demand* lewat tool `load_skill` (atau `[SEARCH:skills|skill=...]`) bersama retrieval referensi FTS4 `SkillReferenceRetriever`, sementara `digital-twin-interviewer` tetap eksklusif pada Sesi Kenali Aku.
5. **Ringkasan Live Sub-App (Selective Budgeting):** Pada pesan ringan/sapaan, ringkasan modul dipadatkan ke metrik kunci; pada pertanyaan spesifik atau lintas-modul (`FocusDomain.KONTEN`, dll.), konteks relevan diperluas:
   * **Daily OS:** Status habit hari ini, streak berturut-turut per-habit (`calculateHabitStreak`) & overall streak, daftar to-do aktif/prioritas & selesai terbaru (beserta ID & checklist).
   * **CuciMoney+:** Daftar buku, akun beserta saldo saat ini, daftar kategori pemasukan & pengeluaran resmi, ringkasan breakdown pemasukan & pengeluaran bulan berjalan per kategori, 5 transaksi terakhir (beserta ID), status Master Budget bulanan, dan ringkasan saldo total pot tabungan Wishlist.
   * **IdeKu & Wishlist (Terpisah):** Bagian **Daftar Ide** (`Fokus Proses`, `Idea Belum` hingga 20 item, `Idea Parkir` hingga 10 item) terpisah tegas dari bagian **Daftar Wishlist** (digabungkan dengan progres pot tabungan CuciMoney+), dengan label `[Tipe=... | Status=... | Prioritas=...]` di setiap item.
   * **Kronik:** 2 entri terbaru secara ringkas + hingga 3 entri aktif yang paling relevan lewat ekspansi imbuhan/sinonim `IndonesianQueryExpander`.
   * **LinkKu:** 4 bookmark publik terbaru (bookmark privat tidak disuntikkan ke prompt).
   * **KontenKu:** Profil kreator ringkas (`Brand IQ`, pilar, persona, CTA library, riwayat review), draf terjadwal terdekat, item aktif per tahap (`IDEA`/`SCRIPTING`/`READY`/`PUBLISHED`), serta sampel `Bank Hook`.
6. **Batasan Keamanan, Privasi, & Izin Eksplisit Chat:** Rem **tidak memiliki akses browsing internet bebas** di dalam chat (hanya mendukung pembacaan URL eksplisit opt-in lewat `read_url` / `[SEARCH:url|...]` yang dilindungi `UrlSafetyFilter` anti-SSRF terhadap IP lokal/privat) dan **tidak dapat mengirim pesan (WhatsApp/SMS/email) atas nama pengguna**; aksi eksternal dibatasi pada `Intent` Android eksplisit (`OPEN_URL`, `SHARE`, alarm, kalender) yang membutuhkan konfirmasi/interaksi pengguna di layar sistem. Selain itu, lewat **`ATURAN IZIN EKSPLISIT (ANTI-INISIATIF SIMPAN)`** di `RemPromptBuilder` & `RemToolDefinitions`, Rem dilarang mencatat/mengubah data secara sepihak saat pengguna hanya berdiskusi konsep, *brainstorming*, curhat, atau menempelkan tautan tanpa perintah eksplisit (kecuali pelaporan transaksi nyata CuciMoney+ dan laporan selesai habit/to-do Daily OS).

### B. Eksekusi Multi-Putaran, Native Tool Calling, & Hybrid FTS4 Search
1. **Round Loop (`RemChatOrchestrator` + `PromptTurnCache` + `ToolCallMode` + `MaxTokensPreset` + `ReasoningEffortPreset`):** Klien mengirim maksimal 10 pesan terakhir + `personalizedPrompt` via SSE (`/chat/completions`) dengan `max_tokens` sesuai preset (`1000` / `1800` / `3000`) serta opsi **Tingkat penalaran** (`Otomatis` / `Rendah` / `Sedang` / `Tinggi` lewat menu `+` di chat utama & Overlay; mode `Sedang` otomatis menjamin lantai `max_tokens >= 1800`, mode `Tinggi` `>= 3000`, dan **Mode Telepon** memakai `Rendah` agar suara cepat keluar, dengan auto-fallback & cache per `(baseUrl, model)` jika endpoint menolak `reasoning_effort`). Sepanjang satu giliran multi-putaran (`step 0..8`), `PromptTurnCache` meng-cache konteks DB/modul statis agar kueri SQLite & penyusunan ringkasan modul tidak diulang pada putaran lanjutan, ditunjang kueri terarah `ChatDao`/`KronikDao` (tanpa full-table scan). Dalam mode **`Otomatis`** (`ToolCallMode.AUTO`), klien mengirim skema **OpenAI Function/Tool Calling** dinamis melalui `RemToolDefinitions.toolsForContext` (`load_skill`, `manage_konten`, dll., sementara `manage_skill` hanya dimuat saat konteks pembuatan/perbaikan skill dan `read_document` hanya dimuat saat ada lampiran `.json`/`.md` di sesi), mengurai `delta.tool_calls` streaming via `ToolCallMapper`, dan **otomatis fallback & cache per `(baseUrl, model)` ke mode Tag Teks** jika endpoint mengembalikan HTTP 400/422 unsupported tool error. Tombol **Stop** di input bar membatalkan `streamJob` dan audio secara instan via `AsistenViewModel.cancelGeneration()`.
2. **Pencarian Arsip Lokal Hibrida FTS4 & Pembaca Dokumen Adaptif (`LocalArchiveSearchEngine` & `ChatDocumentProcessor`):** Saat Rem meminta `[SEARCH:scope|query]` atau memanggil tool `search_archive` / `read_url` / `read_document`, engine menggabungkan **SQLite FTS4 `MATCH`** (`kronik_fts`, `ideku_fts`, `chat_messages_fts`, `kg_nodes_fts`, `user_memories_fts`, `skill_reference_fts`, `content_items_fts`) dengan **`IndonesianQueryExpander`** (stemming imbuhan ringan + sinonim lintas domain) dan **`HybridSearchScorer`** (pembobotan judul/isi BM25-inspired + pencocokan frasa + peluruhan waktu), plus parser filter terstruktur `cuci`/`ideku`/`konten`/`device`/`kg`, pembacaan URL publik opt-in anti-SSRF (`scope = url`, batas 200 KB HTML, ekstrak judul/meta/teks 3.000 karakter), serta pembacaan adaptif dokumen lampiran **`.pdf` / `.md` / `.txt` / `.json`** (`scope = doc`, teks PDF diekstrak offline via `pdfbox-android` / `PdfTextExtractor` tanpa menggandakan file biner PDF; maks 2 dokumen per pesan; anggaran konteks dokumen penuh hingga `120.000` karakter pada jendela chat dengan mempertahankan `maxContentChars` di `ChatSseClient`, *auto-compact fallback* ke `16.000` karakter / peta struktur + chunking `read_document` bila endpoint mengembalikan error *context length*, dan pembersihan + pemulihan otomatis jika model membocorkan markup tool call mentah seperti DSML / Harmony `<|channel|>` di teks streaming), lalu mengembalikan hasil lewat pesan `tool` native (atau sistem teks saat fallback).
3. **Finalisasi Tag, Aksi Terstruktur (`RemActionDispatcher`), & Anti-Ambiguitas:** `ToolCallMapper.mergeIntoParsedFinal` menggabungkan tool call native dan tag teks UI (`[EXPR:...]`, `[CHOICES:...]`). Sebelum mengubah/menghapus data jika kata kunci cocok dengan **lebih dari satu kandidat** (`TargetResolution.Ambiguous`), dispatcher tidak menabrak dan melaporkan daftar kandidat beserta banner agar Rem/pengguna bisa memastikan target.
4. **Post-Reply Background Tasks:** Jika `autoLearnMemory` aktif, `extractAndPersistMemories` membaca petunjuk simpul aktif (`getActiveNodeHints`), mengekstrak fakta baru (`user_memories`) beserta triple Knowledge Graph antarsimpul (`kg_nodes`/`kg_edges`) ke SQLite, menjalankan sinkronisasi sinyal perilaku 0-token (`BehavioralSignalSync` lintas modul termasuk relasi non-`SELF` `MEMOTIVASI`/`MENDUKUNG`), pemadatan berkala mingguan (`compactOldDeprecatedNodes`), serta memperbarui `MemoryProfileData` (kecuali bila `manuallyEdited == true`); lalu `compactSessionIfNeeded` memadatkan riwayat lama bila pesan sesi > 10.

### C. Manajemen Sesi, Kontrol Pesan, & Quick Replies
* **Multi-Sesi & Log Obrolan:** Mendukung buat sesi baru (**Obrolan Baru**), pindah sesi, ubah judul sesi, hapus sesi, serta **Smart Auto-Rollover** (otomatis membuat sesi baru saat pergantian hari atau jeda >= 5 jam jika sesi sebelumnya sudah berisi percakapan).
* **Aksi per Bubble Pesan:** Salin pesan, **Ulangi Jawaban** (*regenerate*), dan **Hapus Pesan** (tekan lama pada bubble).
* **Quick Replies (`[CHOICES:...]`):** Kartu pilihan interaktif di bawah pesan Rem:
  * `single`: tap satu chip langsung mengirim pilihan sebagai pesan balasan (mis. pilih buku *Personal*/*Bisnis*, pilih kategori CuciMoney+, pilih wishlist, atau konfirmasi).
  * `multi`: daftar centang multi-opsi dengan tombol **Kirim**.
* **Input Suara Custom Rem (`RemVoiceInputDialog`) & Mode Telepon Rem (`RemCallScreen`):** Pengenalan suara berbasis Android `SpeechRecognizer` (`id-ID`) dengan dialog custom ber-avatar Rem, animasi ring RMS real-time, toggle opsional **"Kirim otomatis setelah jeda"**, serta tombol aksi dinamis **`Call` / `Send` / `Stop`** di `ChatInputCapsule` untuk masuk ke **Mode Telepon Rem (*Hands-Free Call Mode*)** ala panggilan WhatsApp (tampilan avatar statis + glow pulse RMS, timer durasi, tombol *Mute Mic*, tombol rute output pintar **TWS / BT · Headset · Speaker · Earpiece** via `CallAudioRouter` yang otomatis memprioritaskan TWS/headset & memantau sambungan Bluetooth secara langsung, *Barge-in* untuk menyela, jeda proteksi gema ~260 ms, dan pemutaran Cloud TTS secara *streaming* per kalimat via `CallSentenceSplitter` sambil menjaga WebView Live2D tetap utuh di latar belakang tanpa reload). Ketika opsi **Tetap Jalan Saat Layar Mati** diaktifkan di Setelan (`asisten_call_background_enabled`), siklus pengenalan suara dan *barge-in* dikelola di luar UI oleh `RemCallAudioLoopController` di bawah Foreground Service `RemCallService` (`microphone|mediaPlayback` + `PARTIAL_WAKE_LOCK`), mendukung pilihan mikrofon TWS (`Mic HP (Jernih)` / `Mic TWS (Hybrid)` dengan handshake + jeda *settle* DSP SCO sebelum mulai merekam / `Mic TWS (Instan)`), nada isyarat siap mendengarkan via `CallEarconPlayer` (`res/raw/call_start_listening.wav`, Apache 2.0 Mycroft/OpenVoiceOS, dinormalkan ke mono PCM via `AudioTrack.MODE_STREAM` + `CONTENT_TYPE_SPEECH`) setelah jalur mikrofon/SCO siap, serta mode STT `Bawaan HP` maupun `Cloud STT (Whisper)` (`CallVadRecorder` + `CloudSttClient` `/audio/transcriptions`).
* **Asisten Digital Default & Overlay (`RemAssistOverlayActivity`):** Terdaftar sebagai layanan asisten sistem (`RemVoiceInteractionService` / `ACTION_ASSIST`) agar Rem dapat dipanggil dari atas aplikasi lain melalui *gesture* tahan tombol Home, ketuk asisten suara pada TWS Bluetooth, maupun **Quick Settings Tile ("Tanya Rem", `RemAssistTileService`)**, lengkap dengan kapsul tanya cepat, upload gambar & dokumen `.pdf`/`.md`/`.txt`/`.json`, suara TTS otomatis mengikuti setelan mute, chip **Terbaru** / **Obrolan Baru** / **Buka Rem**, serta peluncur aplikasi & setelan perangkat dengan penutupan overlay otomatis (*auto-dismiss*). Jika opsi **Ketuk Asisten TWS → Mode Telepon** diaktifkan di Setelan dan perangkat audio Bluetooth tersambung, [`RemVoiceInteractionSession`](android/app/src/main/java/com/ecosystemku/assistant/assist/RemVoiceInteractionService.kt) (`AssistCallLaunchPolicy`) langsung meluncurkan Mode Telepon (`ACTION_START_CALL`).

---

## 2. Live2D Stage, Lip-Sync, & Sistem Audio Anti-Bentrok

### A. Live2D Cubism 4 (`stage.html` & `stage.js`)
* Dirender di dalam WebView transparan memakai `PIXI.live2d` (`cubism4.min.js` + `live2dcubismcore.min.js`) dengan pilihan dua kostum di tab **Setelan** (`Maid`: `android/app/src/main/assets/live2d/characters/rem/Character.model3.json` dan `Swimsuit`: `android/app/src/main/assets/live2d/characters/rem_swimsuit/Character.model3.json` yang memakai `.moc3`, `texture_00.png`, dan `physics3.json` swimsuit sambil berbagi `motions/` yang sudah diperbaiki dari `rem/`).
* Mendukung **21 ekspresi & motion** (`happy`, `smile`, `shame`, `sad`, `cry`, `angry`, `surprise`, `serious`, `proud`, `doubt`, `puzzle`, `upset`, `appeal`, `navi`, `wave`, `nod`, `nervous`, `sleepy`, `bow`, `thinking`, `explain`, `none`/`idle`) termasuk variasi tambahan untuk `idle` (`00_Wait_01..03`), `shame`, dan `angry`, serta motion penuh `00_Smile_01` untuk `smile`, lengkap dengan mapping pose tangan (`REM_HAND_MAP`), sinkronisasi pergantian sprite tangan di pertengahan crossfade lengan (`500 ms` seragam termasuk `idle`), urutan layer lengan (`REM_ARM_ORDER_MAP`), kedip mata alami, pernapasan idle, efek keringat gugup (`PARAM_SWEAT`), pelacakan arah sentuhan, *auto-revert* ekspresi ke `none` setelah 6 detik, ganti kostum instan (`StageAPI.setCostume`), serta custom **Wallpaper Stage** (diatur di tab **Setelan**) dengan tingkat gelap (*dim*).
* **Interaksi Sentuh & Idle:** Tap area `head`, `body`, `leg`, gesture mengusap (`pet`), dan pengingat diam (*idle timer* 30 detik) memicu bubble teks lokal + klip suara bawaan + ekspresi.
* **Lip-Sync Real-Time:** `TtsAudioManager` memasang `TeeAudioProcessor` pada `ExoPlayer` untuk menghitung RMS level PCM audio secara real-time, lalu mengirim `stageController.setMouthOpen(level, isSpeaking)` ke WebView pada ~30 fps.

### B. Sistem Audio TTS Terpadu (Cloud + Piper Lokal) & Voice Klip Kontekstual
Klien memakai arsitektur provider modular (`TtsProvider` & `TtsProviderRegistry`) plus mesin offline lokal **Piper VITS (`sherpa-onnx` `v1.12.20`)** (`LocalPiperModelStore` & `LocalPiperTtsEngine`) dengan pilihan `TtsEngineMode` (`AUTO`, `ELEVENLABS`, `FISH_AUDIO`, `LOCAL_PIPER`, `CLIPS_ONLY`) dalam kontrol anti-bentrok terpadu:
1. **ElevenLabs Cloud TTS (`ElevenLabsTtsProvider`):** Konfigurasi per provider di Setelan (**API Key**, **Voice ID**, **Model** default `eleven_flash_v2_5`, **Base URL** default `https://api.elevenlabs.io/v1`, dan **Bahasa TTS**) tersimpan terpisah dan terenkripsi di `ApiKeyStore`. Mengirim `language_code` dinamis untuk model Flash/Turbo v2.5 (atau mengosongkannya saat mode bahasa `auto` agar mendukung campuran) ke endpoint `/text-to-speech/{voice_id}/stream?output_format=mp3_44100_128`, lalu memutar MP3 langsung dari RAM lewat `InMemoryWavRegistry` + `ExoPlayer` di **Chat Biasa** maupun **Mode Telepon (`RemCallScreen`, label `"ElevenLabs · Cloud"`)**.
2. **Fish Audio Cloud TTS (`FishAudioTtsProvider`):** Menggunakan endpoint `/v1/tts` (default model `s2.1-pro-free`) dengan konfigurasi & pilihan **Bahasa TTS** tersendiri (`ApiKeyStore`), mendukung Chat Biasa maupun Mode Telepon (`"Fish Audio · Cloud"`) serta pemutaran MP3 langsung dari RAM lewat `InMemoryWavRegistry` + `ExoPlayer`.
3. **Piper Lokal Offline (`sherpa-onnx` `v1.12.20`):** Pengguna dapat mengimpor paket `rem_piper_android_pack.zip` secara mandiri di **Setelan → AI & Suara → Model Suara Lokal (Offline Piper)** tanpa memperbesar ukuran APK. Ekstraksi berjalan di `Dispatchers.IO` dengan proteksi *Zip Slip* (`canonicalPath`), validasi folder staging (`rem_id.onnx`, `tokens.txt`, `espeak-ng-data/`), penyimpanan persisten ke `filesDir/tts_models/rem_id`, parameter inferensi V2 (`noiseScale = 0.45f`, `lengthScale = 1.0f`, `noiseScaleW = 0.6f`, `numThreads = 2..4`), normalisasi puncak `normalizeAudio(samples, 0.94f)` (`<= 0.95f`) + amplop anti-*click/pop* `applyDeclickEnvelope` (fade-in ~5 ms & fade-out ~22 ms *raised-cosine*) dan *trailing silence* ~45 ms saat drain `AudioTrack`, dan pemutaran `22050 Hz` Mono `ENCODING_PCM_FLOAT` lewat `AudioTrack` yang mendorong `_mouthLevel` Live2D serta menghormati `CallAudioRouter` (`"Lokal · Piper"`).
4. **Tutor Dwibahasa & Penyelarasan Bahasa TTS (`SseTagParser` & `IndonesianTtsNormalizer`):**
   * Teks chat yang ditampilkan kepada pengguna selalu tetap berbahasa **Indonesia**.
   * Saat **Bahasa TTS** = `id` atau `auto`, respons di-stream per kalimat lewat `CallSentenceSplitter`; frasa contoh bahasa asing dalam mode tutor dibungkus `[TTS_SEG:<lang>]...[/TTS_SEG]` (tag disembunyikan di UI, teks asing tetap terlihat) sehingga tiap segmen disintesis dengan `languageCode` masing-masing, dan `IndonesianTtsNormalizer.normalizeForLanguage` hanya aktif pada segmen `id`.
   * Saat **Bahasa TTS** disetel ke bahasa target (`ja`, `en`, atau kode kustom), LLM melampirkan tag `[TTS:<lang>]...[/TTS]` (tetap kompatibel dengan `[JA]...[/JA]`) atau diterjemahkan via `DirectLlmClient` sebelum sintesis.
5. **Bundled Character Voice Clips (`assets/live2d/characters/rem/audio/`, 96 file `.mp3`):**
   * **27 Klip Tap/Idle:** `idle_1..7.mp3`, `head_1..5.mp3`, `pet_1..5.mp3`, `body_1..5.mp3`, `leg_1..5.mp3`.
   * **69 Klip Reaksi Obrolan Otomatis (`RemVoiceClipSelector` dengan anti-repeat):** `ack_1..5.mp3` (`ack_2.mp3` khusus jeda pencarian/tool), `action_done_1..5.mp3`, `action_wishlist_1..2.mp3`, `action_warn_1..2.mp3`, `greet_morning/morning_2/afternoon/afternoon_2/night/night_2/return_1.mp3`, `thanks_1..2.mp3`, `goodnight_1..2.mp3`, `chat_explain_1..6.mp3`, `chat_smile_1..6.mp3`, `chat_neutral_1..2.mp3`, `chat_choices_1..3.mp3`, `chat_encourage_1..3.mp3`, `chat_happy_1..4.mp3`, `chat_proud_1..3.mp3`, `chat_serious_1..3.mp3`, `chat_angry_1.mp3`, `chat_sad_1..3.mp3`, `chat_surprise_1..2.mp3`, `chat_doubt_1..2.mp3`, `chat_puzzle_1..2.mp3`, `chat_shame_1..2.mp3`, `chat_nervous_1..2.mp3`.
6. **Mekanisme Anti-Bentrok, Call Routing (`CallAudioRouter`), & Mute Independen (`TtsAudioManager.kt`):**
   * **Mute Terpisah:** `isTtsMuted` (tombol speaker & menu **"Matikan Suara TTS"**) dan `isClipMuted` (menu **"Matikan Voice Klip"**) dipisah sehingga mematikan TTS AI tidak membungkam voice klip bawaan Rem.
   * **Rantai `AUTO` + Runtime Failover & `playbackGen`:** Dalam mode `AUTO`, sistem mencoba provider Cloud TTS terkonfigurasi (`ElevenLabs` -> `Fish Audio`); jika belum dikonfigurasi **atau** gagal di awal saat runtime (mis. offline), sistem otomatis beralih ke **Piper Lokal** (memakai teks bahasa Indonesia) jika terpasang, baru jatuh ke klip reaksi kontekstual (`RemVoiceClipSelector` / `selectChatVoiceClip`). Pembacaan `playbackGen` mencegah audio/callback lama menabrak pemutaran baru.
   * **Routing Komunikasi Panggilan:** Selama Mode Telepon aktif, `CallAudioRouter` memprioritaskan perangkat eksternal aktif (`TYPE_BLUETOOTH_A2DP` / `TYPE_BLE_HEADSET` / `TYPE_BLUETOOTH_SCO` untuk TWS, maupun headset kabel/USB) menggunakan izin `MODIFY_AUDIO_SETTINGS`, beralih otomatis lewat `AudioDeviceCallback` saat TWS tersambung/terputus, dan memakai `MODE_NORMAL` + `USAGE_MEDIA` (dengan fokus audio aktif) pada Speaker, TWS A2DP, maupun Headset kabel karena mikrofon bergantian mati saat Rem bicara — mencegah bentrok SCO/`SpeechRecognizer` dan menjaga suara panggilan tetap penuh dan jernih (`MODE_IN_COMMUNICATION` hanya untuk `EARPIECE` atau perangkat SCO-only).
7. **Mode Pembaca Dokumen (`@listeningbook`), Pemutar Musik Lokal (`@playmusic`), & Layanan Media Latar (`RemMediaPlaybackService`):**
   * **Tanpa LLM & Zero-Cost (`@listeningbook` & `@playmusic`):** Mengetik `@listeningbook` (atau menekan **"Dengarkan"** pada dokumen) memintas cek API Key LLM dan membacakan `.pdf`/`.md`/`.txt`/`.json` secara gratis offline via **Piper Lokal** (`0.8x–1.5x`). Mengetik `@playmusic` (dengan/tanpa kata kunci judul, artis, nama subfolder, atau `acak`) juga memintas LLM dan memutar lagu langsung dari **folder musik pilihan pengguna** via izin folder SAF (`OpenDocumentTree`, memindai subfolder secara rekursif, mengunci antrean lagu ke folder yang diminta, & hanya mengambil format musik `.mp3`/`.flac`/`.wav`/`.aac`/`.ogg`/`.opus`/`.m4a` berdurasi `>= 5d` sehingga rekaman suara `.amr`/`.3gp` atau di luar folder tidak ikut terbaca) maupun `MusicLibrarySheet` (dilengkapi chip filter per subfolder & thumbnail cover album terskala) / `OpenMultipleDocuments` tanpa menyalin file audio ke memori app; permintaan lagu natural lewat chat (mis. *"Rem, putarin lagu ..."*) turut dilayani via `[DEVICE:PLAY_MUSIC|...]` / tool `play_music` dan `[SEARCH:device|music ...]` (serta penawaran proaktif musik santai saat suasana hati berat/stres).
   * **Layar Player Penuh & Kontrol Lock-Screen (`ListeningPlayerSheet` + `MediaSessionService`):** `RemMediaPlaybackService` menjalankan `DocumentBookPlayer` (`SimpleBasePlayer`) dan `ExoPlayer` musik lokal di balik kontrak generik `PlaybackSource`, otomatis menjeda musik sementara saat Rem berbicara di chat (`pauseForChatTts` / `resumeIfPausedForChatTts`), serta menyediakan *sleep timer*, shuffle/repeat/seek `±10d` untuk musik, bookmark posisi dokumen (`BookBookmarkStore`), dan notifikasi/kontrol media lock-screen Android saat keluar dari app.

---

## 3. Protokol Tag Chat Rem

Respons LLM dapat menyertakan tag tersembunyi berikut (dibersihkan dari bubble chat saat streaming & finalisasi):

| Tag | Fungsi & Keterangan |
| --- | --- |
| `[SEARCH:scope\|kata_kunci]` | Pencarian on-demand 2-tahap ke arsip lokal, dokumen lampiran, & info perangkat (`kronik`, `linkku`, `cuci`, `ideku`, `dailyos`, `konten`, `kg`, `skills`, `doc`, `device`, `url`, `chat`, `all`); scope `cuci` mendukung filter terstruktur `book=...;month=...;from=...;to=...;cat=...;acc=...;dir=...;q=...`; scope `ideku` mendukung filter `type=Idea\|Wishlist;status=...;pri=...;cat=...;q=...` atau query natural (mis. `Idea Belum`); scope `doc` membaca bagian/pencarian isi file `.json`/`.md` terlampir (`file=...;chunk=...;q=...`); scope `konten` mencari draf konten & `Bank Hook`; scope `device` mendukung `battery`, `calendar [YYYY-MM-DD]`, `location`, `reminders`, `apps [filter]`; scope `kg` mencari simpul & relasi Otak Digital |
| `[STRESS:title=...;...]` | Simulasi deterministik 0-token **Future-Self Stress Test** (tool `stress_test`) untuk menguji dampak keputusan 30–90 hari (keuangan/wishlist, beban proyek/habit, target konten, atau trade-off uang vs waktu) tanpa memutasikan data |
| `[CHOICES:single\|Opsi 1\|Opsi 2]` | Menampilkan chip pilihan tunggal di bawah pesan Rem (tap langsung kirim) |
| `[CHOICES:multi\|Opsi 1\|Opsi 2]` | Menampilkan daftar checkbox pilihan ganda + tombol **Kirim** |
| `[MEMORY:SET\|kategori\|fact_key\|nilai]` | Menyimpan atau memperbarui fakta memori personal dari obrolan |
| `[MEMORY:DEL\|fact_key_atau_kata_kunci]` | Menandai fakta memori personal sebagai usang (`deprecated`) tanpa menghapus riwayat |
| `[MEMORY:SUMMARIZE]` | Menyusun ulang dan memperbarui halaman Ringkasan Memori naratif secara langsung dari obrolan (alias: `RINGKAS`, `PROFILE`, `REFRESH_PROFILE`) |
| `[KG:UPDATE\|target\|label\|ringkasan\|tipe\|alasan]` | Memperbarui label, ringkasan, atau tipe simpul aktif di Otak Digital (alias: `EDIT`, `UBAH`) |
| `[KG:ARCHIVE\|target\|alasan]` | Menandai simpul Otak Digital usang (`deprecated`) tanpa menghapus riwayat (alias: `ARSIP`, `USANG`) |
| `[KG:MERGE\|sumber\|tujuan\|alasan]` | Menggabungkan simpul duplikat ke simpul tujuan dan memindahkan sinapsisnya (alias: `GABUNG`) |
| `[EXPR:nama]` | Mengubah ekspresi & motion Live2D (`happy`, `smile`, `shame`, `sad`, `cry`, `angry`, `surprise`, `serious`, `proud`, `doubt`, `puzzle`, `upset`, `appeal`, `navi`, `wave`, `nod`, `nervous`, `sleepy`, `bow`, `thinking`, `explain`, `none`) |
| `[OPEN:app]` | Membuka overlay modul (`kronik`, `linkku`, `cucimoney`, `ideku`, `dailyos`, `kontenku`) dengan verifikasi perintah eksplisit (`shouldAllowOpenApp`) agar tidak terbuka tidak sengaja saat obrolan biasa |
| `[DEVICE:ALARM\|HH:mm\|label]` | Memasang alarm sistem Android lewat `AlarmClock.ACTION_SET_ALARM` (alias: `SET_ALARM`) |
| `[DEVICE:REMINDER\|tgl\|HH:mm\|pesan]` | Menjadwalkan pengingat notifikasi lokal sekali jalan (persisten di `RemReminderEntity`, alias: `SET_REMINDER`, `INGATKAN`) |
| `[DEVICE:DEL_REMINDER\|id_atau_query]` | Membatalkan pengingat terjadwal Rem (alias: `CANCEL_REMINDER`, `HAPUS_REMINDER`) |
| `[DEVICE:TIMER\|durasi\|label]` | Memasang timer sistem / Pomodoro (`25m`, `90s`, `1h`) lewat `AlarmClock.ACTION_SET_TIMER` (alias: `SET_TIMER`, `POMODORO`) |
| `[DEVICE:CAL_ADD\|judul\|tgl\|mulai\|selesai\|lokasi\|catatan]` | Membuka form tambah jadwal kalender perangkat lewat `Intent.ACTION_INSERT` (`CalendarContract`, alias: `CALENDAR_ADD`, `ADD_EVENT`) |
| `[DEVICE:OPEN_URL\|https://...]` | Membuka URL `http`/`https` di browser perangkat (alias: `URL`, `BROWSE`) |
| `[DEVICE:OPEN_APP\|nama_aplikasi]` | Meluncurkan aplikasi Android terpasang lewat pencocokan launcher & alias (`wa`, `yt`, `ig`, dll.) dengan anti-ambiguitas (alias: `LAUNCH_APP`, `BUKA_APP`) |
| `[DEVICE:OPEN_SETTINGS\|bagian]` | Membuka halaman Setelan sistem Android (`wifi`, `bluetooth`, `display`, `sound`, `battery`, `storage`, `assistant`, `apps`, `security`, `date`, `general`) (alias: `SETTINGS`, `BUKA_SETELAN`) |
| `[DEVICE:SHARE\|teks]` | Membuka Android Share Sheet (`Intent.ACTION_SEND`) (alias: `SHARE_TEXT`, `BAGIKAN`) |
| `[KRONIK:ADD\|judul\|isi\|mood]` | Menambah entri jurnal baru ke Kronik |
| `[KRONIK:EDIT\|id_atau_query\|judul\|isi\|mood\|tgl]` | Mengubah judul, isi, mood (`-` untuk hapus mood), atau tanggal entri Kronik yang ada (alias: `UPDATE`, `FIX`) |
| `[KRONIK:DEL\|id_atau_query]` / `[KRONIK:ARCHIVE\|...]` | Menghapus atau mengarsipkan entri Kronik (alias: `DELETE`, `REMOVE`, `HAPUS`, `ARSIP`) |
| `[KRONIK:MERGE\|sumber\|tujuan]` | Menggabungkan isi catatan sumber ke catatan tujuan lalu mengarsipkan catatan sumber (alias: `GABUNG`) |
| `[LINKKU:ADD\|url\|judul\|catatan\|kategori\|tag1,tag2]` | Menyimpan bookmark publik ke LinkKu + auto-fetch metadata URL |
| `[LINKKU:EDIT\|id_atau_query\|judul\|catatan\|kategori\|tag]` | Mengubah bookmark LinkKu publik (bookmark privat ber-PIN terisolasi; `-` untuk hapus catatan/kategori/tag; alias: `UPDATE`, `FIX`) |
| `[LINKKU:DEL\|id_atau_query]` | Menghapus bookmark LinkKu publik dengan `TargetResolution` anti-ambiguitas (alias: `DELETE`, `REMOVE`, `HAPUS`) |
| `[CUCI:ADD\|out/in\|nominal\|judul\|kategori\|akun]` | Mencatat transaksi pengeluaran/pemasukan ke CuciMoney+ (dukungan multi-buku & kategori resmi) |
| `[CUCI:TRANSFER\|nominal\|akun_asal\|akun_tujuan\|buku_ops\|catatan_ops]` | Transfer saldo antar-akun non-tabungan secara atomik (`transferPair`; menolak akun asal == tujuan; alias: `TRF`, `PINDAH`) |
| `[CUCI:EDIT\|id_atau_query\|nominal\|judul\|kategori\|akun\|tgl]` | Mengubah transaksi CuciMoney+ yang ada beserta koreksi saldo otomatis (alias: `UPDATE`, `FIX`; mengecualikan `savingsPot` & `transferPair`) |
| `[CUCI:DEL\|id_atau_query]` | Menghapus transaksi CuciMoney+ & membalik saldo akun terkait (alias: `DELETE`, `REMOVE`, `HAPUS`; mengecualikan `savingsPot`) |
| `[CUCI:SAVE\|nama_wishlist\|nominal\|akun_ops\|buku_ops]` | Menyetor tabungan ke pot tabungan wishlist (alias: `NABUNG`, `DEPOSIT`, `TABUNG`) |
| `[CUCI:REALIZE\|nama_wishlist\|akun_ops\|nominal_beli_ops\|buku_ops]` | Mencairkan tabungan / menandai wishlist sudah kebeli & sinkron status `"Selesai"` di IdeKu (alias: `BELI`, `DONE`, `SELESAI`, `CAIRKAN`) |
| `[IDEKU:ADD\|Idea\|judul\|kategori\|prioritas\|catatan\|jalur]` | Menambah ide baru ke IdeKu |
| `[IDEKU:ADD\|Wishlist\|nama\|harga\|Belanja\|prioritas\|catatan]` | Menambah wishlist ke IdeKu dan menyinkronkannya ke CuciMoney+ |
| `[IDEKU:STATUS\|id_atau_query\|status]` | Mengubah status ide/wishlist (`Belum`, `Proses`, `Parkir`, `Selesai`) + sinkron wishlist ke CuciMoney+ (alias: `DONE`, `SELESAI`, `SET_STATUS`) |
| `[IDEKU:EDIT\|id_atau_query\|judul\|kategori\|prioritas\|catatan\|jalur\|harga]` | Memperbarui detail ide/wishlist di IdeKu (alias: `UPDATE`) |
| `[IDEKU:ARCHIVE\|id_atau_query]` | Memarkir (`status = "Parkir"`) ide/wishlist tanpa menghapus data (alias: `ARSIP`) |
| `[IDEKU:MERGE\|sumber\|tujuan]` | Menggabungkan catatan item sumber ke item tujuan dan memarkir item sumber (alias: `GABUNG`) |
| `[IDEKU:DEL\|id_atau_query]` | Menghapus ide/wishlist dari IdeKu (alias: `DELETE`, `REMOVE`, `HAPUS`) |
| `[DAILYOS:HABIT\|nama\|kategori\|ikon]` | Menambah habit baru di Daily OS |
| `[DAILYOS:EDIT_HABIT\|id_atau_query\|nama\|kategori\|ikon\|hari_aktif_1_7]` | Mengubah detail & jadwal hari aktif habit (`1..7` Senin–Minggu atau `-` setiap hari) sambil mempertahankan riwayat log & checklist (alias: `UPDATE_HABIT`) |
| `[DAILYOS:TODO\|judul\|priority\|YYYY-MM-DD]` | Menambah tugas to-do di Daily OS (`urgent`, `soon`, `normal`) |
| `[DAILYOS:CHECK\|id_atau_query]` / `[DAILYOS:CHECK\|id_atau_query\|item]` | Menandai habit atau to-do selesai hari ini. Dengan `item` (id atau teks sub-task), hanya item checklist itu yang dicentang |
| `[DAILYOS:UNCHECK\|id_atau_query]` / `[DAILYOS:UNCHECK\|id_atau_query\|item]` | Membatalkan centang habit hari ini atau membuka kembali to-do selesai; dengan `item`, hanya item checklist itu yang dibatalkan (alias: `REOPEN`, `BATAL`) |
| `[DAILYOS:EDIT_TODO\|id_atau_query\|judul\|priority\|deadline]` | Mengubah judul, prioritas, atau deadline to-do (`-` untuk menghapus deadline) (alias: `UPDATE_TODO`) |
| `[DAILYOS:DEL_TODO\|id_atau_query]` | Menghapus to-do dari Daily OS (alias: `DELETE_TODO`, `REMOVE_TODO`) |
| `[DAILYOS:ARCHIVE_HABIT\|id_atau_query]` / `[DAILYOS:DEL_HABIT\|id_atau_query]` | Mengarsipkan atau menghapus permanen habit dari Daily OS |
| `[KONTEN:ADD_DRAFT\|judul\|platform\|format\|pilar\|funnel\|hook\|body\|cta\|YYYY-MM-DD]` | Menambah draf konten baru ke KontenKu (tool `manage_konten`; alias: `ADD`, `NEW`) |
| `[KONTEN:EDIT_DRAFT\|id_atau_query\|judul\|hook\|body\|cta\|pilar\|funnel]` | Memperbarui detail draf konten di KontenKu (dengan `TargetResolution` anti-ambiguitas; alias: `EDIT`, `UPDATE`) |
| `[KONTEN:SET_STATUS\|id_atau_query\|status]` | Mengubah tahap pipeline konten (`IDEA`, `SCRIPTING`, `READY`, `PUBLISHED`; alias: `STATUS`) |
| `[KONTEN:SCHEDULE\|id_atau_query\|YYYY-MM-DD\|-]` | Menjadwalkan atau menghapus tanggal tayang konten (`-` untuk melepas jadwal; alias: `JADWAL`, `JADWALKAN`) |
| `[KONTEN:ADD_HOOK\|pola\|teks_hook\|url\|catatan]` | Menyimpan hook baru ke **Bank Hook** (`CURIOSITY`, `CONTRARIAN`, `PAIN_POINT`, `STORY`, `OTHER`; alias: `HOOK`) |
| `[KONTEN:LOG_LEARNING\|id_atau_query\|catatan_pembelajaran\|hasil_aktual]` | Mencatat hasil aktual & insight pembelajaran konten yang sudah tayang (alias: `LEARNING`) |
| `[KONTEN:LOG_REVIEW\|kept\|stopped\|iterate\|summary]` | Menyimpan entri review mingguan ke profil KontenKu (`kept`/`stopped`/`iterate` dipisah `;`; alias: `REVIEW`) |
| `[TTS:<lang>]...[/TTS]` / `[JA]...[/JA]` | Teks terjemahan lisan bahasa target di akhir respons untuk sintesis Cloud TTS saat Bahasa TTS bukan `id`/`auto` |
| `[TTS_SEG:<lang>]...[/TTS_SEG]` | Penanda segmen bahasa asing inline pada mode tutor dwibahasa (tag disembunyikan, teks tetap tampil & dilafalkan sesuai `<lang>`) |

---

## 4. Ekosistem Sub-App Terintegrasi & Setelan

### 1. Daily OS (`dailyos/`)
* **Tabs (`DailyOsTab`):** 4 tab bawah (`HABIT`, `TODO`, `STATS`, `AI`) + tombol **`SETTINGS`** di Top Bar.
* **Fitur:** Habit tracker harian (mendukung sub-task & `activeDaysJson` + log riwayat per tanggal), To-Do dengan mode tampilan `Daftar` & `Kalender` (`DailyOsTodoViewMode`: prioritas `urgent`/`soon`/`normal`, kalender jadwal bulanan per tanggal beserta penjadwalan cepat dari daftar tugas tanpa tanggal, deadline, & sub-task), statistik konsistensi, notifikasi lokal terjadwal (`DailyOsNotificationHelper`), serta 4 mode AI (`coach` briefing harian, `memory` analisis tren 30 hari, `parse_todo` dari teks bebas, dan `recommend_todo`).

### 2. CuciMoney+ (`cucimoney/`)
* **Tabs (`CuciTab`):** `BUKU`, `DOMPET`, `ANALISIS` (`ALL`, `EXPENSE`, `INCOME`, `BUDGET`), `TABUNGAN`, `LAINNYA`, dengan bottom navigation bar terang + FAB `+` terpusat untuk Catat Transaksi (`Pengeluaran`, `Pemasukan`, `Transfer`).
* **Fitur & Visual:** Palet **Obsidian + Lime** dengan angka tabular (`tnum`), sheet transaksi terang pada tab Buku, hero card *"Semua Dompet"* dengan legenda komposisi, kartu dompet vektor realistis (`CuciMoneyWalletCards.kt`: *SeaBank*, *DANA* tiket bertakik, *ShopeePay*, *Dana Cash* uang kertas emerald, serta *Lime Volt*/*Sky Ice*/*Obsidian Matte* yang dapat dipilih per dompet melalui `cm_card_styles`), **ikon vektor Material Icons (`Icons.Outlined.*` via `CuciMoneyIcons.kt`)** untuk akun/dompet, kategori, anggota, & wishlist (dengan fallback kompatibel untuk emoji lama di Room/backup JSON), grafik arus kas dual-spline 6 bulan & ring gauge *Master Budget*, manajemen multi-buku/kategori/anggota, state *Loading*/*Empty*/*Error*, export CSV & backup/restore JSON, dan tabungan Wishlist (setor tabungan, cairkan/batalkan, **Uji Dampak** cepat & simulasi 0-token via `StressTestPreviewSheet`, serta sinkron realisasi **IdeKu**).

### 3. IdeKu (`ideku/`)
* **Mode Tampilan (`IdekuViewMode`):** `GROUP`, `FLAT`, `GRID`.
* **Fitur:** Mengelola **Idea** (lengkap dengan kategori, prioritas, catatan, jalur eksekusi, tombol **"Uji Kapasitas Proyek (0-Token)"**, dan tombol lintas-modul **"Jadikan Konten"** ke KontenKu) dan **Wishlist** (dengan estimasi harga, **"Uji Dampak Beli (0-Token)"**, & sinkronisasi dua arah dengan `CuciWishlistEntity`). Dilengkapi fitur AI **Perkaya** (`mode: "perkaya"`) dan **Breakdown Prompt** (`mode: "breakdown"`).

### 4. Kronik (`kronik/`)
* **Fitur:** Buku jurnal pribadi (mendukung judul, isi markdown/plain, tanggal, pin entri, arsip entri, ekspor/impor JSON) dengan **pengelompokan Bab otomatis per 3 bulan** (`KronikHelpers.groupEntriesIntoChapters`: `Bab I, II, III...` berurutan dari periode catatan pertama, hanya Bab terbaru yang otomatis terbuka di Daftar Isi sedangkan Bab lama terlipat rapi), **11 tema cover & kertas interaktif** (`KronikThemes.kt`: *Espresso Klasik*, *Lavender Orbit*, *Cobalt Studio*, *Crimson Ascent*, *Unwritten Ink*, *Emerald Type*, *Bauhaus Arcs*, *Neon Highlighter*, *Mustard Sketch*, *Azure Horizon*, dan *Terracotta Dune* lengkap dengan pola kertas garis/titik/grid, kustomisasi judul/subjudul/pemilik tersimpan di `KronikCoverStore`, serta sinkronisasi kontras *system bar*), dan **7 status mood** (`Fokus`, `Lelah`, `Terinspirasi`, `Berat`, `Stabil`, `Semangat`, `Kabur`) beserta deteksi mood otomatis berbasis AI.

### 5. LinkKu (`linkku/`)
* **Fitur:** Pengelola bookmark dengan kategori, tag bebas, auto-fetch judul & `og:image`/thumbnail YouTube (`LinkkuMetaClient`), tombol lintas-modul **"Simpan ke Bank Hook"** pada link publik menuju KontenKu, serta **Mode Privat ber-PIN 4-digit** yang mengenkripsi payload privat menggunakan **PBKDF2 (100.000 iterasi, `linkku-salt-v1`) + AES-GCM** (`LinkkuCrypto`).

### 6. KontenKu (`kontenku/`)
* **Tabs (`KontenKuTab`):** `Dapur Konten` (`DAPUR`), `Jadwal` (`JADWAL`), `Profil & Catatan` (`PROFIL`).
* **Fitur:** Studio produksi & strategi konten kreator lokal: pipeline 4 status (*Masih Ide*, *Lagi Ditulis*, *Siap Posting*, *Sudah Tayang*), tujuan ramah pengguna (*Tarik Orang Baru*, *Beri Edukasi*, *Jualan / Ajak Beli*), fitur AI in-app (`KontenKuAiClient`: *3 Variasi Pembuka*, *Ubah Format / Repurpose*, *Bantu Atur Jadwal* checklist preview, & *Saran Pilar*), kalender Senin–Minggu dengan **Uji Target Konten Mingguan (0-Token)**, bar keseimbangan tujuan/pilar + sinkronisasi **"Kirim ke Daily OS"** (`DailyOsTodoEntity`), **Brand IQ** (Audiens, Tone, Guardrails, Pilar, Persona, CTA Library), **Bank Hook** + input suara `RemVoiceInputDialog`, catatan hasil tayang + review mingguan, serta handoff langsung ke obrolan Rem (*Poles Bareng Rem* & *Evaluasi di Chat Rem*) ber-skill `kontenku-strategist`.

### 7. Hesych (`hesych/`)
* **Fitur:** Vault password terenkripsi AES-256-GCM + Argon2id/PBKDF2 + TOTP + deteksi kesehatan/breach + perlindungan `FLAG_SECURE`.

### 8. Setelan, Otak Digital, & Backup Ecosystem ZIP v3 (`SetelanScreen.kt`, `KnowledgeGraphScreen.kt`, `SimilarityBenchmark.kt`)
* **Profil & Konfigurasi AI:** Nama panggilan pengguna, input & uji koneksi LLM, kartu terpadu **Suara Rem (Cloud TTS)** untuk memilih mode (`Otomatis`, `ElevenLabs`, `Fish Audio`, `Klip Bawaan`) dan mengatur **API Key**, **Voice ID**, **Model**, **Base URL**, **Bahasa TTS** (`Auto`, `id`, `ja`, `en`, + kode kustom), serta **Test Suara** per provider secara terpisah, serta bagian **Mode Telepon & TWS** (toggle *Tetap Jalan Saat Layar Mati*, pilihan *Mikrofon saat Pakai TWS*, pilihan *Pengenal Suara (STT)*, dan field opsional `STT_BASE_URL`/`STT_MODEL`/`STT_API_KEY` terenkripsi AES-256-GCM di `ApiKeyStore`).
* **Manajemen Memori & Otak Digital:** Lihat, tambah/ubah/tandai usang `user_memories` (lengkap dengan badge `USANG`), aktifkan/matikan *auto-learn memory* serta toggle **Pertanyaan Refleksi Ringan** (`kgMicroQuestionsEnabled`), edit/tambah/hapus bagian pada **Ringkasan Memori** naratif (dilindungi `manuallyEdited`), serta buka peta jaringan interaktif **Otak Digital (`KnowledgeGraphScreen`)** untuk menjelajah simpul/relasi, memulai **Sesi Kenali Aku**, menambah/mengedit/menghapus simpul & koneksi, memvalidasi simpul secara manual (**Benar** / **Salah** / **Sudah Berubah** + `MENGGANTIKAN`), memadatkan riwayat usang (`>90 hari`, menjaga `SELF` & `NILAI`), menjalankan **Uji Kemiripan (25 Skenario)** (`SimilarityBenchmark`: cek cakupan offline 0-token maupun uji LLM + Graph lintas 5 domain), atau mengekspor skema portabel **Digital Twin JSON (`rem-digital-twin-kg-v1`)**. Tampilan graph dioptimasi untuk skala 500–1.000 simpul lewat batas render terfilter (maks 120 simpul), perhitungan layout di `Dispatchers.Default`, cache pengukuran label `TextLayoutResult`, dan lookup tetangga `O(1)`.
* **Notifikasi & Akses Perangkat:** Pengaturan jadwal harian Daily OS, **Notifikasi Proaktif Lintas Modul** (`ProactiveCheckWorker` + `ProactiveEvaluator` 0-token setiap 4 jam dengan kontrol kategori Keuangan/Habit/Kronik/IdeKu, *Quiet Hours*, batas 2 notif/hari, tombol uji *"Cek Proaktif"*, dan `BootReceiver` pasca-restart), izin runtime **Baca Kalender (`READ_CALENDAR`)**, toggle opt-in **Lokasi Perkiraan (`ACCESS_COARSE_LOCATION`)**, pintasan **Asisten Digital Default** ke Setelan sistem, toggle **Ketuk Asisten TWS → Mode Telepon** (`asisten_tws_assist_direct_call`), serta izin **Abaikan Optimasi Baterai** (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`).
* **Tampilan & Stage:** Mode tema (`system` / `light` / `dark`), pemilihan gambar **Wallpaper Rem** dari galeri + slider *dim* latar belakang, dan reset stage.
* **Export / Import ZIP v3 (`EcosystemBackupRepository`):** Ekspor seluruh data (chat sessions, memori, `knowledge_graph.json`, `assistant/skills/`, `skills_meta.json`, Daily OS, CuciMoney+, IdeKu, Kronik, LinkKu, `kontenku.json`, `hesych.json`) ke satu arsip `.zip` dan impor kembali dengan mode **Merge** atau **Replace** (termasuk dialog dekripsi PIN untuk tautan privat LinkKu).
* **Cloud Backup (Google Drive `appDataFolder`):** Sinkronisasi manual maupun auto-backup terjadwal (`CloudBackupWorker` via `WorkManager`: Mati / Harian / Mingguan, opsi *Wi-Fi only*) ke ruang tersembunyi Google Drive pribadi, lengkap dengan enkripsi opsional passphrase **PBKDF2 + AES-256-GCM (`REMC1`)** (`CloudBackupCrypto`). *(Memerlukan OAuth 2.0 Android Client ID di Google Cloud Console dengan SHA-1 `rem-assistant.jks`.)*

---

## 5. Skema Database Android (Room v22 + FTS4)

`AssistantDatabase` (`version = 22`, `exportSchema = true` -> `android/app/schemas/`) mengelola **28 Entity standar** serta **7 Entitas Virtual FTS4 (`@Fts4`)** (`KronikFtsEntity`, `IdekuFtsEntity`, `ChatMessageFtsEntity`, `KgNodeFtsEntity`, `UserMemoryFtsEntity`, `SkillReferenceFtsEntity`, `ContentItemFtsEntity`) dengan migrasi eksplisit `MIGRATION_1_2` hingga `MIGRATION_21_22` beserta trigger sinkronisasi otomatis Room FTS4:

| Domain | Entity | Peran Utama |
| --- | --- | --- |
| **Chat & Memori** | `ChatSessionEntity` | Sesi obrolan (`id`, `title`, `rollingSummary`, `activeSkillIdsJson`, `createdAt`, `updatedAt`) |
| | `ChatMessageEntity` | Pesan per sesi (`role`, `content`, `expressionTag`, `choicesJson`, `attachmentsJson`, `contextTraceJson`, `createdAt`) |
| | `UserMemoryEntity` | Fakta personal unik berdasarkan `factKey`, kategori, `confidence`, `status` (`active`/`deprecated`), `deprecatedAt`, `supersededBy` |
| | `ConversationSummaryEntity` | Ringkasan sesi percakapan terdahulu |
| **Keahlian & Referensi** | `SkillEntity` | Katalog skill terpadu (`BUILTIN`, `EXTERNAL_SAF`, `INTERNAL`, `enabled`, `isExclusive`, `triggersJson`, `modulesJson`, `body`, `contentHash`) |
| | `SkillReferenceChunkEntity` | Micro-chunk dokumen `references/*.md` per sub-judul (`skillId`, `fileName`, `sourceOrigin`, `sectionTitle`, `content`, `fileHash`) |
| **Knowledge Graph** | `KgNodeEntity` | Simpul konsep diri/pola pikir/kebiasaan/nilai/tujuan (`nodeKey` unik, `nodeType`, `salience`, `sourceType`, `sourceRef`, `confidence`, `status`, `lastConfirmedAt`, `validationState`) |
| | `KgEdgeEntity` | Relasi berarah antar-simpul (`fromNodeId`, `toNodeId`, `relation`, `evidence`, `weight`, `confidence`, `status`, `createdAt`, `lastConfirmedAt`, `sourceType`, `sourceRef`) |
| **Perangkat & Pengingat** | `RemReminderEntity` | Pengingat notifikasi lokal sekali jalan (`id`, `title`, `triggerAtMs`, `fired`, `createdAt`) |
| **Kronik** | `KronikEntryEntity` | Entri jurnal, pin, arsip, `moodStatus`, `moodSvgKey`, `habitsLogJson` |
| **LinkKu** | `LinkkuLinkEntity` | URL, judul, catatan, kategori, `tagsJson`, `isPrivate`, `thumb` |
| | `LinkkuCategoryEntity` | Kategori publik & privat LinkKu |
| **CuciMoney+** | `CuciBookEntity` | Buku kas terpisah |
| | `CuciAccountEntity` | Akun/dompet, saldo, flag `isSavings` |
| | `CuciCategoryEntity` | Kategori transaksi (`income` / `expense` / `both`) |
| | `CuciMemberEntity` | Anggota buku kas |
| | `CuciTransactionEntity` | Transaksi masuk/keluar, `transferPair`, dan `savingsPot` |
| | `CuciMasterBudgetEntity` | Target budget per bulan & kategori |
| | `CuciWishlistEntity` | Target wishlist, tabungan terkumpul (`saved`), status, & realisasi |
| **IdeKu** | `IdekuIdeaEntity` | Ide & wishlist (`type`, `priority`, `status`, `price`, `jalur`) |
| **Daily OS** | `DailyOsHabitEntity` | Habit, jadwal aktif, sub-tasks JSON, & history JSON |
| | `DailyOsTodoEntity` | To-do, prioritas, deadline, status selesai, & sub-tasks JSON |
| **KontenKu** | `ContentProfileEntity` | Brand IQ kreator (`audienceSummary`, `brandTone`, `guardrails`, `pillarsJson`, `personasJson`, `ctaTemplatesJson`, `reviewsJson`) |
| | `ContentItemEntity` | Draf/pipeline konten (`platform`, `format`, `status`, `pillar`, `funnel`, `hook`, `body`, `cta`, `scheduledDate`, `dailyOsTodoId`, `targetNote`/`actualNote`/`learningNote`) |
| | `ContentHookEntity` | Bank Hook (`patternType`, `hookText`, `sourceUrl`, `notes`) |
| **Hesych (Password Vault)** | `HesychItemEntity` | Item vault terenkripsi AES-256-GCM (`title`, `username`, `password`, `totpSecret`, `customFieldsJson`, metadata v6) |
| | `HesychHistoryEntity` | Riwayat password lama per item (maks 10 entri) |
| | `HesychMetaEntity` | Envelope kunci Argon2id/PBKDF2 (`pw_envelope`) & verifier vault |
| **Indeks Pencarian FTS4 (`v21`)** | `KronikFtsEntity` · `IdekuFtsEntity` · `ChatMessageFtsEntity` · `KgNodeFtsEntity` · `UserMemoryFtsEntity` · `SkillReferenceFtsEntity` · `ContentItemFtsEntity` | Tabel virtual `contentEntity` SQLite FTS4 yang disinkronkan otomatis oleh trigger untuk kueri `MATCH` cepat lintas-arsip, referensi skill, & KontenKu |

---

## 6. Struktur Proyek

```text
.
├── android/                           # Proyek Android Native (compileSdk 35, targetSdk 35, minSdk 26)
│   ├── gradle/ & build.gradle.kts     # Konfigurasi Gradle 8.9
│   └── app/
│       ├── build.gradle.kts           # Jetpack Compose, Room + KSP, Media3 ExoPlayer, WorkManager, Play Auth, OkHttp
│       ├── rem-assistant.jks          # Fixed debug/release keystore agar update APK menimpa versi lama
│       └── src/main/
│           ├── assets/live2d/         # stage.html, stage.js, vendor Cubism4/Pixi, model Rem + 96 audio .mp3
│           ├── assets/skills/         # 8 skill markdown bawaan (digital-twin-interviewer, cucimoney, kronik, ideku, kontenku-strategist, future-stress-test, weekly-life-review, rem-skill-architect)
│           └── java/com/ecosystemku/assistant/
│               ├── EcosystemKuApp.kt & MainActivity.kt & CrashActivity.kt
│               ├── assist/            # RemVoiceInteractionService (AssistCallLaunchPolicy), RemVoiceInteractionSessionService, RemVoiceInteractionSession, RemRecognitionService, & RemAssistTileService
│               ├── data/audio/        # TtsAudioManager, CloudTtsPipeline, CallAudioRouter, CallAudioModes, CallEarconPlayer, CallVadRecorder, RemCallService, RemCallAudioLoopController, TtsProvider, ElevenLabsTtsProvider, FishAudioTtsProvider, TtsProviderRegistry, TtsEngineMode, IndonesianTtsNormalizer, InMemoryWavDataSource, LocalPiperModelStore, LocalPiperTtsEngine, & LocalPiperOnnxMetadataHelper (Cloud + Local Piper TTS)
│               ├── data/backup/       # EcosystemBackupRepository, SkillBackupCodec, & KontenKuBackupCodec (ZIP v3 export/import + kontenku.json + hesych.json)
│               ├── data/cloud/        # CloudBackupCrypto, GoogleDriveBackupClient, & CloudBackupWorker
│               ├── data/hesych/       # HesychCrypto, HesychTotp, HesychPasswordGenerator, HesychHealth, HesychBreachChecker, HesychBiometric, HesychBackupCodec, & HesychVaultRepository
│               ├── data/kg/           # KnowledgeGraphModels, KnowledgeGraphRepository, BehavioralSignalSync, & SimilarityBenchmark
│               ├── data/local/        # AssistantDatabase (v21 + FTS4), BoundedLruCache, ChatAttachmentStorage, ChatDocumentProcessor, ApiKeyStore, Entities, FtsEntities, & DAOs (termasuk KontenKuDao)
│               ├── data/network/      # ChatSseClient, CloudSttClient, VisionPayloadHelper, ToolCallingModels, ToolCallMapper, DirectLlmClient, MemoryClient, SseTagParser, & *Client modul (termasuk KontenKuAiClient)
│               ├── data/search/       # IndonesianQueryExpander (stemming & sinonim) & HybridSearchScorer (BM25-inspired + recency)
│               ├── data/skills/       # RemSkillRegistry, SkillMarkdownParser, MarkdownReferenceChunker, SkillFileStore, SkillReferenceRetriever, & ExternalSkillSyncManager
│               ├── device/            # AndroidDeviceBridge (Alarm, Timer, Calendar, URL, Installed App Launcher, System Settings, Share, Battery, Location)
│               ├── domain/asisten/    # AsistenPipelineFactory, RemChatOrchestrator, RemPromptBuilder, RemSessionStore, RemVoiceClipSelector, CallSentenceSplitter, LocalArchiveSearchEngine, & RemActionDispatcher
│               ├── domain/stresstest/ # FutureStressTestModels & FutureStressTestEngine (simulasi keputusan 0-token 30–90 hari lintas modul)
│               ├── live2d/            # Live2DStageController (JS <-> Kotlin bridge)
│               ├── notifications/     # DailyOsNotificationHelper, ProactiveEvaluator, ProactiveCheckWorker, & BootReceiver
│               └── ui/
│                   ├── asisten/       # AsistenScreen, RemCallScreen, RemVoiceInputDialog, AsistenViewModel, AsistenCloudBackupDelegate, AsistenSubAppActions, AsistenProductivityActions, AsistenCuciMoneyActions, & AsistenLifeContentActions
│                   ├── assist/        # RemAssistOverlayActivity, AssistOverlaySheet, & AssistOverlayViewModel
│                   ├── apps/          # AppsHubScreen + cucimoney/, dailyos/, hesych/, ideku/, kontenku/, kronik/, linkku/
│                   ├── components/    # Komponen UI bersama (termasuk RemFormattedText & StressTestPreviewSheet)
│                   ├── kg/            # KnowledgeGraphScreen (Canvas peta Otak Digital, validasi, uji kemiripan, Digital Twin)
│                   ├── navigation/    # BottomNavBar (Asisten, Apps, Setelan)
│                   ├── setelan/       # SetelanScreen (Hub) + SetelanComponents, SetelanAiSuaraPage, SetelanSkillsPage, SetelanMemoriKgPage, SetelanNotifIzinPage, SetelanBackupDataPage, SetelanMemoryDialogs, & SetelanCloudBackupDialog
│                   └── theme/         # Color, Theme, Type (EditorialSerif & UiSans)
└── .github/workflows/
    └── android-apk.yml                # GitHub Actions CI: JDK 17, Android SDK 35, Gradle 8.9 -> Artifact APK
```

---

## 7. Tech Stack, Build APK, & CI/CD

### Tech Stack Utama
* **Android:** Kotlin, Jetpack Compose BOM, Material 3, Room + KSP, Media3 ExoPlayer (`1.x`), WorkManager (`2.10.x`), Google Play Services Auth (`21.4.x`), OkHttp + OkHttp-SSE, Kotlinx Serialization, AndroidX WebKit, Android Keystore (`AES/GCM/NoPadding`), `PIXI.live2d` + Cubism 4 Core di aset Live2D.

### Build Android APK Lokal & CI
* **Lokal:** Buka folder `android/` di Android Studio atau jalankan Gradle Wrapper/Gradle 8.9 dengan JDK 17:
  ```bash
  cd android
  gradle :app:assembleDebug --no-daemon --stacktrace
  ```
  Output APK: `android/app/build/outputs/apk/debug/app-debug.apk` (memakai `signingConfig` `"fixed"` dari `android/app/rem-assistant.jks` agar instalasi APK baru selalu menimpa versi sebelumnya tanpa uninstall).
* **CI/CD GitHub Actions (`.github/workflows/android-apk.yml`):** Otomatis berjalan setiap `push` ke branch `main` (dan mendukung `workflow_dispatch`), menjalankan JVM unit tests + membangun Debug APK (`gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon --stacktrace`) dengan JDK 17 + Android SDK 35 + Gradle 8.9, lalu mengunggah artifact `Asisten-Rem-debug-apk` (retensi 30 hari).

---

## 8. Status Saat Ini & Arah Pengembangan Lanjutan

Bagian ini merangkum posisi proyek saat ini sebagai konteks bagi kontributor atau AI lain yang meninjau kode:

### Yang Sudah Berjalan Baik
* Arsitektur standalone BYOK Android dengan enkripsi key lokal, streaming SSE + **Native OpenAI Tool Calling** (auto-fallback & cache per `(baseUrl, model)` ke Tag Teks), preset `max_tokens`, tombol **Stop** generasi, dialog input suara ber-countdown opsional (*kirim otomatis setelah jeda*), **Mode Telepon Rem (`RemCallScreen`)** *hands-free* ala panggilan WA, dan sistem Cloud TTS modular terpadu (`TtsProvider` + `TtsEngineMode`: ElevenLabs -> Fish Audio -> Voice Klip kontekstual sesuai aksi/ekspresi) dengan tutor dwibahasa `[TTS_SEG:<lang>]` & `[TTS:<lang>]`.
* **Pipeline Modular `domain/asisten/`:** Pemisahan orkestrasi AI (`RemChatOrchestrator`), penyusunan prompt selektif (`RemPromptBuilder`), pemecah kalimat streaming (`CallSentenceSplitter`), mesin pencarian lokal (`LocalArchiveSearchEngine`), dan dispatcher aksi (`RemActionDispatcher` dengan anti-ambiguitas kandidat target) dari `AsistenViewModel.kt`.
* **Personal Knowledge Graph ("Otak Digital" — Room v18 + FTS4):** Ekstraksi triple relasional (`kg_nodes` & `kg_edges`) beserta relasi policy antarsimpul (`MENYEBABKAN`, `BERTENTANGAN`, `MEMOTIVASI`, `CONTOH_DARI`, `MENGGANTIKAN`), deduplikasi semantik (`findSimilarActiveNode` + trigram Dice), metadata sumber/tanggal/confidence, status `active`/`deprecated`/`compacted`, validasi manual per simpul (**Benar** / **Salah** / **Sudah Berubah**), pemadatan riwayat lama (>90 hari tanpa menyentuh `SELF` & `NILAI`), optimasi skala 500–1.000 simpul, **Uji Kemiripan (25 Skenario)** (`SimilarityBenchmark`), injeksi konteks graf aktif berbantuan FTS4 (`queryContextForMessage`), `[SEARCH:kg|...]`, tag `[KG:UPDATE/ARCHIVE/MERGE]`, **Sesi Kenali Aku**, dan ekspor portabel **Digital Twin JSON (`rem-digital-twin-kg-v1`)**.
* **Pencarian Arsip Lokal Hibrida (FTS4 + BM25 + Ekspansi Bahasa Indonesia):** 7 tabel virtual SQLite FTS4 (`kronik_fts`, `ideku_fts`, `chat_messages_fts`, `kg_nodes_fts`, `user_memories_fts`, `skill_reference_fts`, `content_items_fts`) dipadukan dengan `IndonesianQueryExpander` dan `HybridSearchScorer` (0-token).
* **Mode Keahlian Dinamis & Referensi (`RemSkillRegistry` + `SkillReferenceRetriever`):** Seleksi lokal multi-turn untuk 8 skill bawaan (termasuk `kontenku-strategist` & `future-stress-test`), folder eksternal HP (`OpenDocumentTree`), dan skill/referensi internal dengan micro-chunking per sub-judul, pre-retrieval FTS4 *ephemeral*, Meta-Skill `rem-skill-architect`, serta backup ZIP/Drive.
* Sinkronisasi dua arah antara percakapan Rem dan seluruh modul produktivitas termasuk **KontenKu** (mulai dari `[SEARCH:...]`, `[STRESS:...]`, `[CHOICES:...]`, rolling context compaction, `[IDEKU:ARCHIVE/MERGE]`, `[KRONIK:MERGE]`, `[KONTEN:...]`, handoff sesi terfokus, sinkronisasi `KontenKu -> Daily OS`, promosi `IdeKu -> KontenKu`, penyimpanan `LinkKu -> Bank Hook`, hingga realisasi wishlist CuciMoney+ <-> IdeKu).
* Eksekusi fungsi perangkat Android (`AndroidDeviceBridge` + pengingat persisten `RemReminderEntity` + peluncur aplikasi/setelan sistem) serta integrasi **Asisten Digital Default** (`RemAssistOverlayActivity`, `RemVoiceInteractionService`, `RemRecognitionService`, & Quick Settings Tile `"Tanya Rem"`), dengan batasan keamanan tegas (tanpa akses internet chat bebas dan tanpa kirim pesan atas nama pengguna).
* Backup/Restore portabel lintas-modul via ZIP v3 (termasuk `knowledge_graph.json`, `assistant/skills/`, `skills_meta.json`, `kontenku.json`, & `hesych.json`) maupun **Cloud Backup Google Drive (`appDataFolder`)** + Auto-Backup `WorkManager` & enkripsi passphrase AES-256-GCM.

### Area Terbuka & Kandidat Pengembangan Berikutnya
1. **Automated Testing:** Telah tersedia unit test JVM (`isReturnDefaultValues = true` + pure-JVM `BoundedLruCache`) untuk `BoundedLruCacheTest`, `ChatContextTraceCodecTest`, `ChatDocumentProcessorTest`, `ChatDocumentToolTest`, `DocumentSpeechPlannerTest`, `BookBookmarkStoreTest`, `DocumentBookPlayerHelpersTest`, `LocalMusicSearchHelpersTest`, `ListeningCommandHelperTest`, `RemOrchestratorStatusTest`, `RemVoiceClipSelectorTest`, `FutureStressTestEngineTest`, `StressTestToolMappingTest`, `LocalPiperAudioHelpersTest`, `LocalPiperModelStoreTest`, `LocalPiperOnnxMetadataHelperTest`, `LinkkuCryptoTest`, `CloudBackupCryptoTest`, `KnowledgeGraphModelsTest`, `BehavioralSignalSyncTest`, `SimilarityBenchmarkTest`, `SseTagParserTest`, `SseTagParserSkillTest`, `ToolCallMapperTest`, `ToolCallMapperSkillTest`, `RemActionTargetResolutionTest`, `RemSessionStoreTest`, `AndroidDeviceBridgeAppMatchTest`, `AssistCallLaunchPolicyTest`, `CloudSttClientTest`, `CallAudioPolicyTest`, `CallEarconParserTest`, `CuciMoneyBalanceTest`, `CuciMoneyIconsTest`, `TtsAudioHelpersTest`, `TtsAudioPolicyTest`, `ApiKeyStoreTtsTest`, `VoiceTranscriptHelperTest`, `CallSentenceSplitterTest`, `IndonesianQueryExpanderTest`, `HybridSearchScorerTest`, `RemSkillRegistryTest`, `SkillMarkdownParserTest`, `MarkdownReferenceChunkerTest`, `SkillFileStoreTest`, `SkillReferenceRetrieverTest`, `ExternalSkillReconcilerTest`, `RemPromptBuilderSkillTest`, `RemPromptBuilderOptimizationTest`, `EcosystemSkillBackupTest`, `DailyOsChecklistHelpersTest`, `DailyOsTodoCalendarHelpersTest`, `MemoryClientParsingTest`, `ProactiveEvaluatorTest`, `RemRichTextParserTest`, `HesychCryptoTest`, `HesychTotpTest`, `HesychPasswordGeneratorTest`, `HesychHealthTest`, `HesychBreachTest`, dan `HesychBackupCodecTest`, serta instrumented test migrasi Room (`AssistantDatabaseMigrationTest` dengan `MigrationTestHelper` & `exportSchema = true` di `src/androidTest/`).
2. **Modularisasi UI/Parser Lanjutan (Opsional):** Wiring pipeline AI (`AsistenPipelineFactory`), *action factory* sub-app (`AsistenSubAppActions` + `AsistenProductivityActions`, `AsistenCuciMoneyActions`, `AsistenLifeContentActions`), backup ZIP/Cloud Drive (`AsistenCloudBackupDelegate`), serta sub-halaman & dialog `SetelanScreen.kt` sudah dipisah ke file modular. Pemecahan file UI/parser yang tersisa (`AsistenScreen.kt`, `DailyOsScreen.kt`, `LinkkuScreen.kt`, `SseTagParser.kt`, `KontenKuScreen.kt`) bersifat opsional — dapat dipecah bertahap hanya jika suatu saat sering dimodifikasi bersama.
