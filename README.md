# EcosystemKu — Asisten Rem (Android)

**EcosystemKu — Asisten Rem** (`com.ecosystemku.assistant`) adalah aplikasi **Android Native** dengan karakter interaktif **Live2D (Cubism 4 — Rem)**, ikon launcher kustom (`ic_launcher_rem_photo.jpg`), arsitektur 3-tab (**Asisten** · **Apps** · **Setelan**), serta **6 modul produktivitas & utilitas lokal**: **Daily OS**, **CuciMoney+**, **IdeKu**, **Kronik**, **LinkKu**, dan **Hesych**.

Repositori ini difokuskan **100% pada aplikasi Android (`android/`)**:
* **Android Native App (`android/`):** Kotlin + Jetpack Compose + Material 3 + Room SQLite (**v24** + **11 indeks B-tree** + **6 tabel FTS4**) + WebView Live2D + Media3 ExoPlayer + Piper VITS lokal (`sherpa-onnx`) — berjalan **100% standalone (BYOK / Bring Your Own Key)** langsung dari perangkat ke penyedia LLM & TTS pilihan pengguna.

---

## Daftar Isi
- [Arsitektur Sistem](#arsitektur-sistem)
- [1. Asisten Virtual Rem & Pipeline Konteks](#1-asisten-virtual-rem--pipeline-konteks)
- [2. Live2D Stage, Sistem Audio TTS, & Pemutar Media](#2-live2d-stage-sistem-audio-tts--pemutar-media)
- [3. Protokol Tag Chat Rem](#3-protokol-tag-chat-rem)
- [4. Ekosistem Sub-App, Setelan, & Komponen UI](#4-ekosistem-sub-app-setelan--komponen-ui)
- [5. Skema Database Android (Room v24 + FTS4)](#5-skema-database-android-room-v24--fts4)
- [6. Struktur Proyek](#6-struktur-proyek)
- [7. Android Studio, Signing, Build APK, & CI/CD](#7-android-studio-signing-build-apk--cicd)
- [8. Status Saat Ini & Pengujian Otomatis](#8-status-saat-ini--pengujian-otomatis)

---

## Arsitektur Sistem

Aplikasi Android bersifat **standalone** dan berkomunikasi langsung dengan endpoint API pilihan pengguna tanpa server perantara:

```mermaid
flowchart LR
    subgraph Android["Android Native (Standalone BYOK)"]
        UI["Jetpack Compose UI\n(Asisten · Apps · Setelan · Otak Digital)"]
        VM["AsistenViewModel\n(StateFlow, Sessions, Sub-Apps)"]
        ORCH["domain/asisten Pipeline\n(Orchestrator · PromptBuilder · SearchEngine · ActionDispatcher)"]
        DB[("Room SQLite v24\n25 Entities + 11 Indeks + 6 FTS4 Virtual Tables")]
        KS["ApiKeyStore\n(Android Keystore AES-256-GCM)"]
        WV["WebView Live2D\n(stage.html + stage.js + Cubism 4)"]
        EXO["TtsAudioManager\n(ExoPlayer + Piper VITS + AudioTrack)"]
        MEDIA["RemMediaPlaybackService\n(@listeningbook + @playmusic)"]
        DEV["AndroidDeviceBridge\n(Alarm, Timer, Calendar, Apps, Battery, Location)"]
        UI <--> VM
        VM <--> ORCH
        ORCH <--> DB
        ORCH --> KS
        VM <--> WV
        ORCH <--> EXO
        VM <--> MEDIA
        ORCH <--> DEV
        EXO -->|mouthLevel RMS| WV
    end

    LLM["OpenAI-Compatible LLM API\n(/chat/completions SSE, Tools & Non-Stream)"]
    EL["ElevenLabs Cloud TTS API\n(https://api.elevenlabs.io/v1)"]
    FISH["Fish Audio TTS API\n(https://api.fish.audio/v1/tts)"]
    WEB["Target URLs\n(LinkKu Meta & Opt-In URL Reader)"]

    ORCH -->|ChatSseClient / DirectLlmClient| LLM
    EXO -->|Direct MP3 Stream TTS| EL
    EXO -->|Direct MP3 TTS| FISH
    ORCH -->|LinkkuMetaClient + UrlSafetyFilter| WEB
```

### Arah & Fokus Produk
Aplikasi ini tidak meniru ChatGPT, Claude, atau aplikasi chat AI umum lainnya. Fokus utamanya adalah membangun kedekatan seperti sebuah *relationship*: Rem hadir sebagai partner dan teman curhat yang menemani proses berkembang hingga sukses. Proyek ini tidak mengejar analisis website, output yang kompleks, atau otomatisasi. Prioritasnya adalah mengoptimalkan fitur yang menjadi keunikan dan keunggulan aplikasi ini sendiri. Meski begitu, ide fitur dari aplikasi lain tetap terbuka untuk diimplementasikan jika memang cocok.

### Prinsip Desain Kunci
* **Bring Your Own Key (BYOK), Zero Hardcoded Secrets:** Tidak ada API key bawaan di repositori. Kredensial LLM, Vision, STT, ElevenLabs, dan Fish Audio disimpan terenkripsi **AES-256-GCM** di `AndroidKeyStore` (`ApiKeyStore.kt`).
* **Koneksi Langsung Tanpa Proxy Server:** Seluruh client jaringan Android (`ChatSseClient` & `HesychViewModel` berbagi pool `AppHttpClient`, ditambah `DirectLlmClient`, `CloudSttClient`, `TtsAudioManager`, `MemoryClient`, `KronikMoodClient`, `IdekuAiClient`, `DailyOsAiClient`, `LinkkuMetaClient`) berkomunikasi langsung ke endpoint tujuan.
* **WebView Terbatas & Terisolasi:** Seluruh UI memakai Jetpack Compose; `WebView` hanya dipakai di layer panggung Live2D (`WebViewAssetLoader` untuk `android/app/src/main/assets/live2d/`) dan pratinjau offline sandboxed `RemArtifactViewerDialog` (untuk artefak `svg`/`html` tanpa akses file, jaringan, maupun `@JavascriptInterface`).
* **Local-First & Portable:** Seluruh data obrolan, memori, Knowledge Graph, skill, dan 6 modul produktivitas tersimpan lokal di SQLite/filesDir serta dapat di-export/import sebagai **Ecosystem ZIP v3** maupun **Cloud Backup Google Drive (`appDataFolder`)**.
* **Diagnostik Crash Terisolasi:** `EcosystemKuApp` memasang `UncaughtExceptionHandler` yang mengalihkan crash ke `CrashActivity` pada proses terpisah (`:crash`) dengan stacktrace lengkap dan tombol **Salin Error**.

---

## 1. Asisten Virtual Rem & Pipeline Konteks

Pipeline AI dipisahkan dari `AsistenViewModel` ke paket [`domain/asisten/`](android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/) (`AsistenPipelineFactory`, `RemChatOrchestrator`, `RemPromptBuilder`, `RemSessionStore`, `LocalArchiveSearchEngine`, `RemActionDispatcher`, `RemVoiceClipSelector`, `SubAppSnapshotLoader`, `CallSentenceSplitter`, `CallTurnEndpointHelper`, `ListeningCommandHelper`, `QuickMentionCommandExecutor`):

### A. Penyusunan Prompt Selektif (`RemPromptBuilder`)
Sebelum memanggil LLM, klien menyusun konteks adaptif dengan *token budgeting* selektif:
1. **Persona Dasar & Rule TTS Kondisional:** Aturan karakter Rem sebagai partner setia, teman curhat, dan asisten personal (identitas & kisah latar *Re:Zero*, blok **Sikap Partner & Teman Curhat** berisi prinsip *listening-first*, anti-klise robot, emosi utuh & komitmen sehat, jujur anti-menyanjung berbasis kondisi nyata, serta selaras tempo, 7 contoh dialog *few-shot*, panggilan `"Tuan"` dengan pengecualian sudut pandang untuk contoh dialog/skrip pihak ketiga & skenario simulasi, jawaban padat untuk chat biasa serta ringkas 3–5 inti + tanya konteks untuk pertanyaan strategi luas tanpa situasi nyata, Markdown ringan terstruktur untuk analisis termasuk tabel ringkas 2–3 kolom & blok ```` ```flow ```` bila sesuai konteks tanpa `—`, teks lisan polos di Mode Telepon, larangan `[CHOICES:...]` saat curhat emosional murni, `ATURAN MUSIK & STRES` tanpa tombol musik otomatis saat curhat biasa, serta 21 tag `[EXPR:...]` + `none`), plus **Instruksi Gaya Tambahan** opsional (disisipkan di antara `BASE_PERSONA_PROMPT` dan `BASE_PROTOCOL_PROMPT`) dan aturan bahasa TTS (`[TTS:<lang>]` / `[JA]...[/JA]` atau `[TTS_SEG:en]...[/TTS_SEG]` saat model Inggris Piper aktif) sesuai `TtsEngineMode` aktif dan status mute. Mode **Tag Teks** vs addendum **Native Tool Calling** disuntikkan sesuai `ToolCallMode`.
2. **Konteks Waktu Lokal, Jeda Pesan, Suasana Emosional (`RemEmotionalState`), & Kondisi Panggung Live2D:** Hari, tanggal, jam perangkat, kategori waktu (`pagi`/`siang`/`sore`/`malam`), durasi jeda sejak pesan user terakhir (`formatElapsedGapId`), serta blok dinamis **Kondisi Panggung Saat Ini** (nama + deskripsi visual kostum aktif, partikel/kepadatan efektif termasuk override jadwal otomatis, status latar bawaan/kustom + `%` redup, tampil/sembunyi, dan daftar kostum tersedia; otomatis dihilangkan pada Mode Overlay). Blok **Suasana & Kedekatan** ditempatkan di dekat akhir prompt (bobot resensi tinggi) berisi **tahap kedekatan satu arah** (`Awal` / `Akrab` / `Sangat dekat` dengan panduan perilaku konkret, 0-token dari `countByRole`/`getEarliestCreatedAtByRole` + `memoryProfile.sections`/`rawTopMemories.size >= 8` agar tidak turun-naik per pesan), **durasi kebersamaan nyata** (`formatRelationshipDurationLine`), **penanda larut malam** (`formatLateNightLine`), dan **mood carry-over** ringan (45 menit dari `expressionTag` balasan terakhir di sesi aktif, termasuk nuansa `doubt` dan pelunakan alami).
3. **Lapisan Memori 4-Tingkat + Knowledge Graph ("Otak Digital"):**
   * **Ringkasan Memori Naratif (`MemoryProfileData`):** Profil terstruktur (`1–5` bagian, termasuk *Jejak Perjalanan* bila relevan) yang diperbarui secara **inkremental** oleh `MemoryClient` dengan menyertakan `existingProfile` agar tonggak perjalanan lama tidak hilang saat fakta/ringkasan melewati batas `60`/`10`. Dilindungi flag `manuallyEdited` (edit manual user tidak tertimpa; tag `[MEMORY:SET]`/`[MEMORY:DEL]` memakai `didRequestProfileSummarize = false` agar hanya `[MEMORY:SUMMARIZE]`/tombol refresh manual yang memaksa overwrite) serta `shouldAcceptAutoProfileUpdate` untuk menolak hasil kosong atau menyusut drastis.
   * **Personal Knowledge Graph ("Otak Digital" — `kg_nodes` & `kg_edges`):** Graf relasional berbobot (`SELF`, `NILAI`, `POLA_PIKIR`, `KEBIASAAN`, `TUJUAN`, `EMOSI_PEMICU`, `KEPUTUSAN`, `MINAT`, `ORANG`, `KONTEKS`) dengan relasi (`MENYEBABKAN`, `BERTENTANGAN`, `MEMOTIVASI`, `CONTOH_DARI`, `MENGGANTIKAN`). Setiap giliran mengambil hingga 14 relasi aktif paling relevan (`queryContextForMessage` via FTS4 `kg_nodes_fts` + ekspansi sinonim Indonesia), melakukan deduplikasi semantik (`findSimilarActiveNode` + trigram Dice), serta memadatkan simpul `deprecated` >90 hari (`compactOldDeprecatedNodes`) sambil tetap menjaga simpul `SELF` dan `NILAI`.
   * **Memori Fakta Teratas (`user_memories`):** Hingga 20 fakta personal aktif (`identitas`, `preferensi`, `kebiasaan`, `tujuan`, `catatan`) yang dipilih oleh `selectRelevantMemories` — memprioritaskan kecocokan pesan saat ini via FTS4 (`searchFtsActive` + `HybridSearchScorer`, maks `12`), menjaga fakta inti `identitas`/`tujuan`, lalu melengkapi sisanya dari `getTopMemories(20)` tanpa menambah kuota token.
   * **Ringkasan Sesi Lalu Berlapis (`conversation_summaries`):** `selectLayeredSummaries` mengambil maks `5` ringkasan berpenanda `[YYYY-MM]` secara kronologis dari jendela `40` ringkasan terbaru (2 terbaru + maks 2 relevan dengan pesan saat ini + 1 jangkar terlama sebagai tonggak awal) agar riwayat panjang tetap teringat sambil menjaga token tetap irit.
   * **Rolling Context Compaction (`rollingSummary` di `chat_sessions`):** Pemadatan inkremental bila pesan dalam satu sesi melebihi 16 pesan (`RAW_HISTORY_WINDOW_SIZE`), dengan ambang *re-compaction* tiap `>= 2` pesan overflow baru dan instruksi mempertahankan kesepakatan/aturan sementara sesi (mis. panggilan sementara, *roleplay*, batas waktu).
4. **Progressive Disclosure Keahlian & Referensi (`RemSkillRegistry` + `SkillReferenceRetriever`):**
   * Jika `skillsEnabled` aktif, `RemSkillSelector` menyuntikkan katalog Layer 1 ringkas di prefix statis prompt dari 3 sumber: **7 skill bawaan** (`assets/skills/`), sinkronisasi folder eksternal HP via `OpenDocumentTree` (`ExternalSkillSyncManager`), dan skill/referensi internal di `filesDir/skills/` (`SkillFileStore`).
   * Pencocokan **hybrid** (`selectSkillsProgressive` dengan `enableHybridAutoTrigger = true` di atas ambang `HYBRID_AUTO_TRIGGER_MIN_SCORE = 64f`, pencocokan trigger *whole-phrase* dan *stem*-only untuk trigger satu konsep agar kata harian tidak bertabrakan sinonim, pengetatan `matchesKronikReflection` agar curhat/stres/cemas biasa tidak dibajak ke mode CBT, + fallback `load_skill` / `[SEARCH:skills|...]`), katalog Layer 1 berperingkat relevansi pesan (`2.200` char *compact* / `3.000` char penuh + catatan skill tersisa), batas `20` nama file referensi inline di Layer 2, cache `negative_triggers` (ditegakkan juga di `LocalArchiveSearchEngine` / `SkillReferenceRetriever`), pemangkasan modul tak relevan (`modules` frontmatter), alokasi anggaran instruksi adaptif (*water-filling* `RemSkillSelector.DEFAULT_MAX_TOTAL_CHARS = 3.400` char yang dipakai seragam oleh `allocateSkillBodies`, `RemPromptBuilder`, `SkillReferenceRetriever`, dan indikator editor `SetelanSkillsPage`), *auto-decay* pintar (`idleTurns` di-reset saat pesan relevan skor `>= 58f` atau menyentuh modul skill aktif, lepas setelah 2 giliran netral/pindah domain), pre-retrieval FTS4 *ephemeral* dari `MarkdownReferenceChunker` (hingga 5 potongan / `3.200` char dengan larangan menyebut nama file referensi `.md` & menjaga konsistensi peran; pool `400` chunk; `load_skill`/`[SEARCH:skills|...]` `maxTotalChars = 3.600` & `outputLimit = 5.800` + sinonim marketing/sales/psikologi/negosiasi/bisnis/iklan/retensi/ghosting di `IndonesianQueryExpander`), serta pembuatan/perbaikan skill melalui `manage_skill` / `[SKILL_SAVE]...[/SKILL_SAVE]` (`rem-skill-architect`). `digital-twin-interviewer` tetap eksklusif untuk **Sesi Kenali Aku**.
5. **Ringkasan Live Sub-App (Selective Budgeting):** Pada obrolan umum/sapaan/curhat (`focusedDomains` kosong) seluruh 5 modul aktif tetap ringkas 1 baris agar tidak mencemari konteks (`"curhat"` dilepas dari `FocusDomain.KRONIK`); modul hanya diperluas saat disebut/relevan (`FocusDomain`: **Daily OS** termasuk jumlah/5 To-Do selesai terbaru terurut `completedAt` via `selectRecentDoneTodos`, **CuciMoney+**, **IdeKu & Wishlist** terpisah, **Kronik** via `IndonesianQueryExpander`, **LinkKu** publik saja) atau pada permintaan review lintas modul eksplisit (`semua modul`, `lintas modul`, `review/evaluasi/rekap minggu`, atau skill `weekly-life-review`). Aturan penutup menegaskan agar memori/modul dipakai hanya saat relevan, blok `ATURAN PENTING KEUANGAN` hanya disisipkan saat konteks menyentuh keuangan (`shouldIncludeFinanceRules`), serta blok **`SUMBER KEBENARAN & ANTI-MENGARANG`** menetapkan bahwa data modul live (`CuciMoney+`, `Daily OS`, `IdeKu`) selalu mengalahkan ringkasan/memori/chat lama/edge `[HISTORIS]`, melarang mengarang janji/aturan/hitungan frekuensi yang tidak tercatat, dan mewajibkan cek arsip dulu saat klaim atau janji dibantah pengguna (diperkuat pelunakan carry-over `doubt`/`angry` di `RemEmotionalState`).
6. **Batasan Keamanan, Privasi, & Izin Eksplisit:** Rem tidak memiliki akses browsing internet bebas di chat (hanya `read_url` / `[SEARCH:url|...]` opt-in yang dilindungi `UrlSafetyFilter` anti-SSRF) dan tidak dapat mengirim WA/SMS/email atas nama pengguna; aksi eksternal dibatasi pada `Intent` sistem Android eksplisit. Lewat **`ATURAN IZIN EKSPLISIT (ANTI-INISIATIF SIMPAN)`**, Rem dilarang mencatat/mengubah data saat diskusi konsep atau curhat tanpa perintah eksplisit (kecuali laporan transaksi nyata CuciMoney+ dan laporan selesai habit/to-do Daily OS).

### B. Eksekusi Multi-Putaran, Native Tool Calling, & Hybrid FTS4 Search
1. **Round Loop (`RemChatOrchestrator` + `PromptTurnCache` + `ReasoningEffortPreset`):**
   * Mengirim maksimal 16 pesan terakhir (`RAW_HISTORY_WINDOW_SIZE`) + `personalizedPrompt` via SSE (`/chat/completions`) dengan preset `max_tokens` (`1000` / `1800` / `3000`) dan opsi **Tingkat penalaran** (`Otomatis` / `Rendah` / `Sedang` / `Tinggi` lewat `ReasoningEffortMenuSection` di chat utama & Overlay; `Sedang` menjaga lantai `max_tokens >= 1800`, `Tinggi >= 3000`, Mode Telepon memakai `Rendah`, dengan auto-fallback & cache per `(baseUrl, model)` bila endpoint menolak `reasoning_effort`).
   * Dalam mode `Otomatis` (`ToolCallMode.AUTO`), `RemToolDefinitions.toolsForContext` menyusun skema **OpenAI Tool Calling** dinamis (`manage_skill` hanya saat konteks skill, `read_document` hanya saat ada lampiran dokumen, serta di Mode Temporary membatasi `device_action` khusus `set_costume`/`set_particle`/`set_stage`), mengurai `delta.tool_calls` via `ToolCallMapper`, menyaring kebocoran markup DSML/Harmony `<|channel|>` di `SseTagParser`, memulihkan respons kosong/`max_tokens` reasoning, dan otomatis *fallback* + cache ke mode Tag Teks jika endpoint mengembalikan HTTP 400/422.
   * Sepanjang giliran multi-putaran (`step 0..8`), `PromptTurnCache` meng-cache konteks DB statis tanpa full-table scan (`SubAppSnapshotLoader` memuat snapshot modul secara on-demand, dan `invalidateSubAppContext()` membersihkan seluruh 7 slot cache: `subAppContext`, `base`, `skillKey`, `skillSlice`, `candidateJournals`, `modulesKey`, `modulesSlice`). Tombol **Stop** membatalkan `streamJob` dan audio seketika.
2. **Pencarian Arsip Lokal Hibrida FTS4 & Pembaca Dokumen Adaptif (`LocalArchiveSearchEngine` & `ChatDocumentProcessor`):**
   * Menggabungkan **SQLite FTS4 `MATCH`** (6 tabel virtual) dengan `IndonesianQueryExpander` dan `HybridSearchScorer` (BM25-inspired + frasa + *recency decay*), plus parser filter terstruktur `cuci`/`ideku`/`device`/`kg`.
   * Mendukung **Multimodal Input (Vision)** maks 2 gambar/pesan (`VisionPayloadHelper`) serta lampiran **`.pdf` / `.md` / `.txt` / `.json`** maks 2 dokumen/pesan (`ChatAttachmentStorage`): PDF diekstrak offline via `pdfbox-android` (`PdfTextExtractor`) langsung dari stream tanpa menduplikasi biner, disaring header/footer berulang & nomor halaman, dengan anggaran dokumen hingga `120.000` karakter (`maxContentChars` di `ChatSseClient`) dan *auto-compact fallback* ke `16.000` karakter + peta struktur & pembacaan bertahap `read_document`.
3. **Finalisasi Tag & UI Observability:**
   * `ToolCallMapper.mergeIntoParsedFinal` menggabungkan tool call native dan tag UI (`[EXPR:...]`, `[CHOICES:...]`). Aksi mutasi dilindungi `TargetResolution.Ambiguous`.
   * UI chat menampilkan indikator langkah spesifik + penghitung detik live (`ThinkingStatusBubble` & `StageStatusPill`), pill sumber konteks dapat-diperluas (`ContextTraceStrip` dari `contextTraceJson` lengkap dengan pintasan `"Buka"` modul), **kartu hasil aksi (`ChatActionReceiptsCard`)** dengan tombol **`Buka`** & **`Batal`/Undo** (menumpang `contextTraceJson` via `ChatActionReceiptItem` tanpa migrasi Room, untuk aksi `add`/`transfer`/`check` lintas Kronik, LinkKu, CuciMoney+, IdeKu, & Daily OS; label historis `konten` tetap tampil *read-only*), dan chip kontrol skill aktif (`ActiveSessionSkillsBar`). `RemFormattedText` mendukung blok kode/draf berpagar (```` ```...``` ````) dengan scroll horizontal + tombol **`Salin`** (`RemCodeBlockCard`), **tabel Markdown ringkas inline** (`RemMarkdownTableCard`: muat 2–3 kolom di bubble chat + *horizontal scroll* otomatis untuk 4+ kolom/teks panjang), **diagram alur & arsitektur inline** (`RemFlowDiagramCard` untuk blok ```` ```flow ````/`diagram` dengan panah `->`/`<->` & node paralel `[A; B; C]`), **kartu artifact ala Claude untuk blok `svg`/`html`** (`RemArtifactPreview.kt`: `RemArtifactCard` ringkas yang membuka `RemArtifactViewerDialog` full-screen dengan toggle **`Pratinjau | Kode`**, `WebView` offline terisolasi ber-CSP tanpa akses file/jaringan/`@JavascriptInterface`, toggle latar gelap/terang SVG, *syntax highlighting* & nomor baris, tombol salin, serta simpan `.svg`/`.html` via SAF), seleksi teks sebagian (`SelectionContainer` + `DisableSelection` pada header tombol, diagram, & kartu artifact, dimatikan saat streaming aktif), serta tautan `[judul](https://...)` dan URL `http`/`https` yang dapat diketuk (`LinkAnnotation.Url`). `inputText`, `streamingText`, `thinkingStatus`, dan `idleBubbleText` diisolasi ke `StateFlow` terpisah untuk menghindari rekomposisi global.
4. **Post-Reply Background Tasks:** Bila `autoLearnMemory` aktif, `extractAndPersistMemories` melacak ID pesan terakhir per sesi (`asisten_mem_last_extracted_msg_ids`) agar hanya giliran baru yang diekstrak (pesan lama dikirim sebagai konteks baca-saja), melewati giliran basa-basi/sapaan pendek via `MemoryClient.shouldSkipExtraction` (kecuali Sesi Kenali Aku), menyuplai hingga `60` fakta aktif gabungan (relevan + terbaru + confidence tertinggi) lewat `selectExistingFactsForExtraction`, menyaring perumpamaan/metafora/cerita fiksi/candaan/pengandaian diri (`MemoryNoiseFilter.hasNonFactualFraming`), mewajibkan ambang `confidence >= 0.72f` dan verifikasi kutipan `evidence` dari kalimat asli user (`parseAndFilterExtraction`, `isEvidenceGroundedInUserText`), menyaring duplikat makna/polaritas via `findNearDuplicateFact`, memperbarui `user_memories`, `kg_nodes`/`kg_edges`, menjalankan `BehavioralSignalSync` 0-token, `compactOldDeprecatedNodes`, serta memperbarui `MemoryProfileData` (kecuali `manuallyEdited == true`), lalu `compactSessionIfNeeded` memadatkan sesi >16 pesan (re-compaction tiap `>= 2` pesan overflow baru, menjaga kesepakatan/aturan sementara sesi).

### C. Sesi, Input Suara, Mode Telepon, & Asisten Sistem
* **Multi-Sesi & Log Obrolan:** Buat sesi baru, pindah sesi, ubah judul, hapus sesi, `observeRecent(150)`, serta **Smart Auto-Rollover** (otomatis sesi baru saat jeda `>= 12 jam`, tanpa memutus obrolan saat lewat tengah malam). Aksi per bubble: salin, *regenerate*, dan hapus pesan.
* **Obrolan Temporary (Ketat Read-Only):** Berbasis memori sementara (ID lokal negatif), tidak disimpan ke Room/memori/Knowledge Graph, memblokir mutasi tool/tag modul & perangkat lain (namun tetap mengizinkan kontrol tampilan panggung Live2D — kostum, partikel, tampil/sembunyikan panggung — bila diminta eksplisit), dan membersihkan lampiran sementara otomatis saat keluar.
* **Mode Chat Aja / Sembunyikan Rem:** Dapat dipicu dari menu `...` maupun gestur tarik sheet chat ke atas (`< 0.22f`); mempertahankan WebView di `0.dp` tanpa reload dan mensenyapkan audio chat biasa sambil menjaga Mode Telepon tetap bersuara.
* **Quick Replies (`[CHOICES:...]`):** Mode `single` (tap langsung kirim) dan `multi` (checkbox + **Kirim**).
* **Input Suara (`RemVoiceInputDialog`) & Mode Telepon (`RemCallScreen`):**
  * Dialog suara berbasis `SpeechRecognizer` (`id-ID`) dengan animasi ring RMS dan toggle opsional *"Kirim otomatis setelah jeda"* (~1,5 detik).
  * **Mode Telepon Hands-Free:** Dipicu dari tombol dinamis `Call`/`Send`/`Stop` di `ChatInputCapsule`. Dilengkapi `CallAudioRouter` (rute otomatis TWS/BT · Headset · Speaker · Earpiece via `AudioDeviceCallback`), `CallTurnEndpointHelper` (penyangga jeda napas adaptif `900 ms – 2.050 ms` + tombol cepat **"Kirim sekarang"**), `CallBargeInMonitor` (sela suara *hands-free* memakai `AudioRecord(VOICE_COMMUNICATION)` + hardware `AcousticEchoCanceler`/`NoiseSuppressor` + toggle *"Sela Suara: Otomatis/Manual"*), sinkronisasi konteks terucap via `getSpokenTextSnapshot()` + penanda `[disela]`, `CallSentenceSplitter` streaming per kalimat, perintah suara `[DEVICE:END_CALL]` dan kontrol media, serta opsi **Tetap Jalan Saat Layar Mati** melalui Foreground Service `RemCallService` (`microphone|mediaPlayback` + `PARTIAL_WAKE_LOCK`) + `RemCallAudioLoopController` (pilihan `Mic HP (Jernih)`, `Mic TWS (Hybrid)`, `Mic TWS (Instan)` + `CallEarconPlayer` `res/raw/call_start_listening.wav` + STT `Bawaan HP` atau `Cloud STT (Whisper)` via `CallVadRecorder` & `CloudSttClient`).
* **Asisten Digital Default & Overlay (`RemAssistOverlayActivity`):**
  * Terdaftar via `RemVoiceInteractionService`, `RemRecognitionService`, dan **Quick Settings Tile ("Tanya Rem", `RemAssistTileService`)**.
  * Menangani intent `ASSIST` (tahan Home -> tetap di Overlay tanya cepat + upload gambar/dokumen + launcher app/setelan) maupun pemicu Bluetooth `VOICE_COMMAND` / `VOICE_SEARCH_HANDS_FREE`, serta `AssistCallLaunchPolicy` yang dapat langsung membuka Mode Telepon (`ACTION_START_CALL`) khusus pemicu TWS jika opsi aktif dan Bluetooth tersambung.

---

## 2. Live2D Stage, Sistem Audio TTS, & Pemutar Media

### A. Live2D Cubism 4 (`stage.html` & `stage.js`)
* Dirender offline via `WebViewAssetLoader` memakai `PIXI.live2d` (`cubism4.min.js` + `live2dcubismcore.min.js`) dengan latar solid `#0F0E0C`, `preserveDrawingBuffer: false`, `antialias: true`, resolusi WebGL hingga `3x` DPR, serta dukungan wallpaper kustom di layer `#stage-bg` + `#stage-bg-dim` (`WebViewAssetLoader.InternalStoragePathHandler` + `StageAPI.setBackground`).
* Dua kostum bawaan tersedia di **Setelan → Tampilan** (`Maid`: `assets/live2d/characters/rem/Character.model3.json` dan `Swimsuit`: `assets/live2d/characters/rem_swimsuit/Character.model3.json` yang berbagi `motions/` dari `rem/`), ditambah dukungan **kostum kustom impor ZIP** (`CostumeStore`), **efek partikel panggung** 2-layer Canvas 2D (`particles.js` + sprite sheet transparan `assets/live2d/particles/particles_4x4.png`: `sakura`, `leaves`, `autumn`, `rain`, `snow`, `bubbles`, `fireflies`, `embers`, `sparkles`, `bokeh`, + `none`, kepadatan `low`/`medium`/`high`, ~30 FPS cap & ikut `pause/resume`), serta **Jadwal Otomatis Panggung 4 slot** (`Pagi 05:00` · `Siang 11:00` · `Sore 15:00` · `Malam 18:30`, jam dapat diedit) untuk wallpaper multi-slot (`StageWallpaperStorage`), kostum, dan partikel dengan toggle terpisah (`StageScheduleModels` / `StageScheduleResolver` / `StageParticleModels`), *override* manual hingga slot berikutnya, sanitasi otomatis saat kostum dihapus, dan penundaan pergantian model saat Rem sedang bicara/`isThinking`/Mode Telepon.
* Mendukung **21 ekspresi & motion** (`happy`, `smile`/`00_Smile_01`, `shame`, `sad`, `cry`, `angry`, `surprise`, `serious`, `proud`, `doubt`, `puzzle`, `upset`, `appeal`, `navi`, `wave`, `nod`, `nervous`, `sleepy`, `bow`, `thinking`, `explain`, `none`/`idle` 1–3) lengkap dengan `REM_HAND_MAP`, `REM_ARM_ORDER_MAP`, `MotionPriority.FORCE` (`3`), anti-repeat variasi motion (`appeal` 3×, `idle` 3×, dll.), `idleMotionFadingDuration` `900 ms` & `motionFadingDuration` `800 ms`, sinkronisasi `tickRemHand` (delay `0,36s`/`0,45s`, *hysteresis* `ARM_ORDER`, & *damper* halus bahu/lengan/tangan), pengecualian kelopak `sleepy`/`bow` dan gerak mata `nervous`/`thinking`, `PARAM_SWEAT`, satu ticker terpadu *adaptive FPS* (`24 FPS` idle, `60 FPS` aktif), `paramIndexCache`, `ResizeObserver` rAF, jeda render otomatis saat tertutup (`StageAPI.pause/resume` + `visibilitychange`), auto-recovery `webgl_context_lost` / `renderer_gone` + tombol **Muat Ulang**, dan **lip-sync RMS ~30 fps** dari `TtsAudioManager`.
* **Interaksi Sentuh, Idle, & Ambient Mood:** Tap area `head`, `body`, `leg`, gestur mengusap (`pet`), dan *idle timer* 30 detik memicu bubble teks lokal + voice klip bawaan + ekspresi (dengan anti-repeat per kategori). Saat keyboard terbuka atau input teks sedang terisi, *idle timer* dijeda / voice *auto-idle* dibisukan (`setImeVisible` + `shouldPlayStageBubbleClip`); saat jendela chat terbuka tanpa mengetik, voice *auto-idle* tetap berputar normal, dan klip tap/pet/sapaan/chat tetap bersuara normal. Saat kembali ke `idle`, `StageAPI.setAmbientMood` menahan ekspresi dasar halus (`warm`, `concerned`, `pout`, `shy`, `focused`, `sleepy` + kelopak sayu `0,80x` larut malam) sesuai suasana obrolan sesi aktif.

### B. Sistem Audio TTS Terpadu (Cloud + Piper Lokal) & Voice Klip Kontekstual
Klien memakai arsitektur provider modular (`TtsProvider` & `TtsProviderRegistry`) ditambah mesin offline **Piper VITS (`sherpa-onnx` `v1.12.20`)** dengan pilihan `TtsEngineMode` (`AUTO`, `ELEVENLABS`, `FISH_AUDIO`, `LOCAL_PIPER`, `CLIPS_ONLY`):
1. **ElevenLabs Cloud TTS (`ElevenLabsTtsProvider`):** Konfigurasi terpisah di `ApiKeyStore` (`API Key`, `Voice ID`, `Model` default `eleven_flash_v2_5`, `Base URL`, `Bahasa TTS`), `HTTP/1.1` + auto-retry (`TtsHttpHelpers.executeAudioCall`), memutar MP3 langsung dari RAM via `InMemoryWavRegistry` + `ExoPlayer`.
2. **Fish Audio Cloud TTS (`FishAudioTtsProvider`):** Endpoint `/v1/tts` (default model `s2.1-pro-free`) dengan konfigurasi dan pilihan bahasa tersendiri + `InMemoryWavRegistry` + `ExoPlayer`.
3. **Piper Lokal Offline (`LocalPiperModelStore`, `LocalPiperOnnxMetadataHelper`, `LocalPiperTtsEngine`):**
   * Impor mandiri melalui ZIP di Setelan tanpa membebani ukuran APK: mendukung paket tunggal (`rem_piper_android_pack.zip`: `rem_id.onnx`, `tokens.txt`, `espeak-ng-data/`) maupun paket **dwibahasa (`rem_piper_bilingual_pack.zip`)** dengan tambahan `rem_en.onnx`, `rem_en.onnx.json`, dan `tokens_en.txt` di `filesDir/tts_models/rem_id`.
   * Dilindungi anti *Zip Slip* (`canonicalPath`), *atomic staging swap*, injeksi otomatis `metadata_props` ONNX protobuf (`LocalPiperOnnxMetadataHelper`), sanitasi `tokens.txt`/`tokens_en.txt` (UTF-8 BOM & pembersihan alias diftong multi-codepoint untuk kompatibilitas `sherpa-onnx`), penjaga anti *crash-loop* via `asisten_prefs` (karantina setelah 2 init terhenti berturut-turut, auto-expire 10 menit), satu `LocalPiperEngineHolder` bersama dengan cache 2 slot (`id` + `en`) & watchdog timeout `generate()`, auto-unload saat idle 10 menit / `onTrimMemory`, batas panjang teks longgar (`20.000` karakter, maks `400` chunk), kalibrasi `.onnx.json` / default V2 (`noiseScale = 0.45f`, `lengthScale = 1.0f`, `noiseScaleW = 0.6f`), normalisasi puncak `<= 0.95f` + `applyDeclickEnvelope` + *trailing silence* ~45 ms, serta pemutaran **`22050 Hz` Mono `ENCODING_PCM_16BIT`** lewat `AudioTrack` (dengan pemulihan otomatis saat `ERROR_DEAD_OBJECT`).
4. **Tutor Dwibahasa & Normalisasi (`SseTagParser` & `IndonesianTtsNormalizer`):**
   * Teks chat tetap berbahasa Indonesia; saat model `en` Piper aktif atau `Bahasa TTS` = `id`/`auto`, segmen `[TTS_SEG:<lang>]...[/TTS_SEG]` serta deteksi kalimat Inggris utuh/kamus pelafalan kata asing ringan dilafalkan sesuai bahasanya sementara `IndonesianTtsNormalizer` menormalkan angka/terbilang pada segmen `id`. Saat bahasa target eksplisit (`ja`, `en`, dll.), memakai `[TTS:<lang>]...[/TTS]` / `[JA]...[/JA]`.
5. **124 Bundled Character Voice Clips (`assets/live2d/characters/rem/audio/`):**
   * **27 Klip Tap/Idle:** `idle_1..7.mp3`, `head_1..5.mp3`, `pet_1..5.mp3`, `body_1..5.mp3`, `leg_1..5.mp3`.
   * **97 Klip Reaksi Obrolan Otomatis (`RemVoiceClipSelector` dengan anti-repeat & history window):** `ack_1..5.mp3` (`ack_2.mp3` khusus jeda pencarian/tool), `action_done_1..5.mp3`, `action_wishlist_1..2.mp3`, `action_warn_1..2.mp3`, `greet_morning/morning_2/afternoon/afternoon_2/night/night_2/return_1..3.mp3`, `thanks_1..2.mp3`, `goodnight_1..2.mp3`, `chat_explain_1..6.mp3`, `chat_smile_1..6.mp3`, `chat_neutral_1..2.mp3`, `chat_choices_1..3.mp3`, `chat_encourage_1..4.mp3`, `chat_happy_1..4.mp3`, `chat_appeal_1..3.mp3`, `chat_proud_1..4.mp3`, `chat_serious_1..3.mp3`, `chat_angry_1..4.mp3`, `chat_upset_1..4.mp3`, `chat_sad_1..4.mp3`, `chat_cry_1..3.mp3`, `chat_surprise_1..3.mp3`, `chat_doubt_1..4.mp3`, `chat_puzzle_1..3.mp3`, `chat_shame_1..4.mp3`, `chat_nervous_1..4.mp3`, `chat_sleepy_1..2.mp3`.
6. **Anti-Bentrok & Mute Terpisah (`TtsAudioManager`):** `isTtsMuted` dan `isClipMuted` dipisah; `AUTO` melakukan runtime failover (`ElevenLabs` -> `Fish Audio` -> `Piper Lokal` -> `RemVoiceClipSelector`); `playbackGen` mencegah audio lama menabrak giliran baru; dan pada Mode Telepon, `CallAudioRouter` memakai `MODE_NORMAL` + `USAGE_MEDIA` pada Speaker/TWS A2DP/Headset kabel dan `MODE_IN_COMMUNICATION` hanya untuk `EARPIECE` atau SCO-only.

### C. Pemutar Dokumen (`@listeningbook`), Musik Lokal (`@playmusic`), & Pintas `@` 0-Token
* **Zero-Cost & Pintas LLM (Chat Utama & Asisten Sistem/Overlay):** Autocomplete `MentionCommandSuggestionsPopup` (ikon terpisah per `MentionCommandKind` di `AsistenScreen` dan `RemAssistOverlayActivity`) mendukung **6 perintah `@` tanpa memanggil LLM**:
  * `@listeningbook` *(atau **"Dengarkan"** di kartu dokumen)* & `@playmusic` via `ListeningCommandHelper` dan `RemMediaPlaybackService`.
  * **`@ambient`** *(mis. `@ambient hujan 30m`, `@ambient fokus kafe 1 jam`, `@ambient stop`)*, **`@todo`** *(mis. `@todo Beli galon`, `@todo Kirim laporan !urgent 2026-12-27`, `@todo done laporan`)*, **`@habit`** *(centang habit hari ini dengan cek jadwal & anti-dobel)*, dan **`@cuci`** *(mis. `@cuci 25k kopi`, `@cuci in 500k freelance @seabank #gaji` via `SseTagParser.parseAmountRupiah`)* melalui `QuickMentionParser` & `QuickMentionCommandExecutor` (dilindungi anti-ambiguitas; pada **Obrolan Temporary read-only**, `@ambient` tetap diizinkan sedangkan `@todo`/`@habit`/`@cuci` ditolak; input hanya dikosongkan bila perintah berhasil).
* **Layanan Media Latar (`RemMediaPlaybackService` + `PlaybackSource`):** `MediaSessionService` menjalankan `DocumentBookPlayer` (`SimpleBasePlayer` + `DocumentSpeechPlanner` dengan paragraph-unwrapping, kamus singkatan, dwibahasa ID+EN via Piper, lookahead kalimat, auto-resume `AUDIOFOCUS_GAIN`, bookmark SHA-256 `BookBookmarkStore`, kecepatan `0.8x–1.5x`) dan `ExoPlayer` musik lokal *lazy-init* (`LocalMusicRepository` via folder SAF `OpenDocumentTree` dengan pemindaian subfolder rekursif, chip filter folder & thumbnail album di `MusicLibrarySheet`, filter `.mp3`/`.flac`/`.wav`/`.aac`/`.ogg`/`.opus`/`.m4a` durasi `>= 5d`, shuffle/repeat-all/seek `±10d`, sleep timer, serta notifikasi lock-screen via `ListeningPlayerSheet`). Musik otomatis dijeda sementara saat Rem berbicara di chat.

### D. Ambient Sound Mixer (`AmbientMixerSheet`, `AmbientPlaybackController`, & `AmbientPlaybackService`)
* **23 Kanal Suara Alam & Suasana (Background-Capable):** Dibuka dari tombol `GraphicEq` di header chat Asisten, **Setelan → Panggung & Suasana**, maupun lewat perintah chat/Assistant System (`[DEVICE:AMBIENT|nama|durasi]` / `[DEVICE:STOP_AMBIENT]` atau tool `device_action: play_ambient/stop_ambient`). Memadukan **17 file audio bawaan** (`assets/ambient/`, kredit & lisensi lengkap di `SOUND_CREDITS.md` — 12 `.ogg` dari [`rafaelmardojai/blanket`](https://github.com/rafaelmardojai/blanket): `rain`, `storm`, `waves`, `city`, `train`, `birds`, `wind`, `stream`, `boat`, `summer-night`, `fireplace`, `coffee-shop`; plus 5 `.mp3` CC0/CC BY dari Freesound: `rain-window`, `snow-wind`, `frogs`, `furin`, `keyboard`; dikecualikan dari kompresi `noCompress` agar `openFd` cepat), **5 generator prosedural 0 KB** (`AudioTrack MODE_STATIC`: `brown_noise`, `pink_noise`, `white_noise`, `soft_fan`, `clock_tick`), dan slot impor **`custom_music`** (`.mp3`/`.ogg`/`.m4a`/`.wav`, cocok untuk musik suasana **Lyria 3**).
* **Ringan, Latar Belakang, & Kooperatif:** Dikelola oleh singleton `AmbientPlaybackController` + Foreground Service `AmbientPlaybackService` (`mediaPlayback`, `PARTIAL_WAKE_LOCK`, notifikasi kontrol **Jeda/Putar** & **Matikan**) sehingga tetap berjalan saat layar mati atau setelah Assist Overlay ditutup. `MediaPlayer`/`AudioTrack` dibuat *lazy* hanya saat volume kanal `> 0%` dan langsung di-release saat dijeda, dimatikan, atau timer habis; dilengkapi **9 preset bawaan + Mixes kustom**, **Timer *fade-out* 15 detik terakhir** (preset cepat `15/30/45/60/120 mnt` maupun durasi bebas `1–480 mnt` / `8 jam` dari perintah chat/suara), serta *ducking* otomatis (`×0.30` saat Rem berbicara di chat maupun Overlay, mute saat Mode Telepon).

---

## 3. Protokol Tag Chat Rem

Respons LLM dapat menyertakan tag tersembunyi berikut (dibersihkan dari bubble chat saat streaming & finalisasi, serta disinkronkan dengan Native Tool Calling):

| Tag | Fungsi & Keterangan |
| --- | --- |
| `[SEARCH:scope\|kata_kunci]` | Pencarian on-demand 2-tahap ke arsip lokal, dokumen lampiran, & info perangkat (`kronik`, `linkku`, `cuci`, `ideku`, `dailyos`, `kg`, `skills`, `doc`, `device`, `url`, `chat`, `all`); `cuci` mendukung filter `book=...;month=...;from=...;to=...;cat=...;acc=...;dir=...;q=...`; `ideku` mendukung `type=...;status=...;pri=...;cat=...;q=...`; `doc` membaca bagian/pencarian file lampiran (`file=...;chunk=...;q=...`); `device` mendukung `battery`, `calendar [YYYY-MM-DD]`, `location`, `reminders`, `apps [filter]`, `music` |
| `[STRESS:title=...;...]` | Simulasi deterministik 0-token **Future-Self Stress Test** (tool `stress_test`) untuk menguji dampak keputusan 30–90 hari tanpa mengubah data |
| `[CHOICES:single\|Opsi 1\|Opsi 2]` | Menampilkan chip pilihan tunggal di bawah pesan Rem (tap langsung kirim) |
| `[CHOICES:multi\|Opsi 1\|Opsi 2]` | Menampilkan daftar checkbox pilihan ganda + tombol **Kirim** |
| `[MEMORY:SET\|kategori\|fact_key\|nilai]` | Menyimpan atau memperbarui fakta memori personal dari obrolan |
| `[MEMORY:DEL\|fact_key_atau_kata_kunci]` | Menandai fakta memori personal sebagai `deprecated` tanpa menghapus riwayat |
| `[MEMORY:SUMMARIZE]` | Menyusun ulang dan memperbarui Ringkasan Memori naratif (alias: `RINGKAS`, `PROFILE`, `REFRESH_PROFILE`) |
| `[KG:UPDATE\|target\|label\|ringkasan\|tipe\|alasan]` | Memperbarui label, ringkasan, atau tipe simpul aktif di Otak Digital (alias: `EDIT`, `UBAH`) |
| `[KG:ARCHIVE\|target\|alasan]` | Menandai simpul Otak Digital usang (`deprecated`) tanpa menghapus riwayat (alias: `ARSIP`, `USANG`) |
| `[KG:MERGE\|sumber\|tujuan\|alasan]` | Menggabungkan simpul duplikat ke simpul tujuan dan memindahkan sinapsisnya (alias: `GABUNG`) |
| `[SKILL_SAVE]...[/SKILL_SAVE]` | Menyimpan/memperbarui skill internal & file referensi Markdown (`filesDir/skills/`, sejajar dengan tool `manage_skill`) |
| `[EXPR:nama]` | Mengubah ekspresi & motion Live2D (21 ekspresi + `none`) |
| `[OPEN:app]` | Membuka overlay modul (`kronik`, `linkku`, `cucimoney`, `ideku`, `dailyos`) dengan verifikasi perintah eksplisit (`shouldAllowOpenApp`) |
| `[DEVICE:ALARM\|HH:mm\|label]` | Memasang alarm sistem Android via `AlarmClock.ACTION_SET_ALARM` (alias: `SET_ALARM`) |
| `[DEVICE:REMINDER\|tgl\|HH:mm\|pesan]` | Menjadwalkan pengingat notifikasi lokal persisten (`RemReminderEntity`, alias: `SET_REMINDER`, `INGATKAN`) |
| `[DEVICE:DEL_REMINDER\|id_atau_query]` | Membatalkan pengingat terjadwal Rem (alias: `CANCEL_REMINDER`, `HAPUS_REMINDER`) |
| `[DEVICE:TIMER\|durasi\|label]` | Memasang timer sistem / Pomodoro (`25m`, `90s`, `1h`, alias: `SET_TIMER`, `POMODORO`) |
| `[DEVICE:CAL_ADD\|judul\|tgl\|mulai\|selesai\|lokasi\|catatan]` | Membuka form tambah acara kalender lewat `Intent.ACTION_INSERT` (alias: `CALENDAR_ADD`, `ADD_EVENT`) |
| `[DEVICE:OPEN_URL\|https://...]` | Membuka URL `http`/`https` di browser perangkat (alias: `URL`, `BROWSE`) |
| `[DEVICE:OPEN_APP\|nama_aplikasi]` | Meluncurkan aplikasi terpasang lewat launcher & alias dengan anti-ambiguitas (alias: `LAUNCH_APP`, `BUKA_APP`, `APP`) |
| `[DEVICE:OPEN_SETTINGS\|bagian]` | Membuka halaman Setelan sistem Android (`wifi`, `bluetooth`, `display`, `sound`, `battery`, `storage`, `assistant`, `apps`, `security`, `date`, `general`, dll.) |
| `[DEVICE:SHARE\|teks]` | Membuka Android Share Sheet (`Intent.ACTION_SEND`, alias: `SHARE_TEXT`, `BAGIKAN`) |
| `[DEVICE:AMBIENT\|preset_atau_kanal\|durasi]` / `STOP_AMBIENT` | Memutar/mengatur durasi bebas (`30m`, `2h`, `1h30m`, `0`) atau mematikan Suara Alam di background lewat `AmbientPlaybackService` (alias: `PLAY_AMBIENT`, `SUARA_ALAM`, `MATIKAN_SUARA_ALAM`) |
| `[DEVICE:COSTUME\|nama]` / `[DEVICE:PARTICLE\|efek\|kepadatan]` / `[DEVICE:STAGE\|tampil/sembunyi]` | Mengganti kostum Rem (fuzzy + alias, ditunda otomatis bila sedang bicara/telepon), mengatur efek/kepadatan partikel panggung (`STOP_PARTICLE` untuk mati), atau menampilkan/menyembunyikan panggung Live2D (`HIDE_STAGE`, `SHOW_STAGE`; layar utama saja) |
| `[DEVICE:PLAY_MUSIC\|query]` | Memutar musik lokal dari folder SAF (judul/artis/nama subfolder/`acak`, alias: `MUSIC`, `PUTAR_MUSIK`, `PLAY_SONG`) |
| `[DEVICE:STOP_MEDIA]` / `PAUSE_MEDIA` / `RESUME_MEDIA` / `NEXT_MEDIA` / `PREV_MEDIA` | Mengontrol pemutaran `@playmusic` & `@listeningbook` lewat suara/chat (`STOP_MUSIC`, `PAUSE_MUSIC`, `RESUME_MUSIC`, `NEXT_SONG`, `PREV_SONG`, beserta alias Indonesia) |
| `[DEVICE:END_CALL]` | Mengakhiri Mode Telepon aktif lewat perintah suara (alias: `HANG_UP`, `TUTUP_TELEPON`, `TUTUP_CALL`, `AKHIRI_PANGGILAN`) |
| `[KRONIK:ADD\|judul\|isi\|mood]` | Menambah entri jurnal baru ke Kronik |
| `[KRONIK:EDIT\|id_atau_query\|judul\|isi\|mood\|tgl]` | Mengubah entri Kronik (`-` untuk hapus mood, alias: `UPDATE`, `FIX`) |
| `[KRONIK:DEL\|id_atau_query]` / `[KRONIK:ARCHIVE\|...]` | Menghapus atau mengarsipkan entri Kronik (alias: `DELETE`, `REMOVE`, `HAPUS`, `ARSIP`) |
| `[KRONIK:MERGE\|sumber\|tujuan]` | Menggabungkan isi catatan sumber ke tujuan lalu mengarsipkan sumber (alias: `GABUNG`) |
| `[LINKKU:ADD\|url\|judul\|catatan\|kategori\|tag1,tag2]` | Menyimpan bookmark publik ke LinkKu + auto-fetch metadata URL |
| `[LINKKU:EDIT\|id_atau_query\|judul\|catatan\|kategori\|tag]` | Mengubah bookmark LinkKu publik (bookmark privat ber-PIN terisolasi; alias: `UPDATE`, `FIX`) |
| `[LINKKU:DEL\|id_atau_query]` | Menghapus bookmark LinkKu publik dengan `TargetResolution` anti-ambiguitas |
| `[CUCI:ADD\|out/in\|nominal\|judul\|kategori\|akun]` | Mencatat transaksi pengeluaran/pemasukan ke CuciMoney+ |
| `[CUCI:TRANSFER\|nominal\|akun_asal\|akun_tujuan\|buku_ops\|catatan_ops]` | Transfer saldo antar-akun non-tabungan secara atomik (`transferPair`; alias: `TRF`, `PINDAH`) |
| `[CUCI:EDIT\|id_atau_query\|nominal\|judul\|kategori\|akun\|tgl]` | Mengubah transaksi CuciMoney+ & koreksi saldo otomatis (mengecualikan `savingsPot` & `transferPair`) |
| `[CUCI:DEL\|id_atau_query]` | Menghapus transaksi & membalik saldo akun terkait (mengecualikan `savingsPot`) |
| `[CUCI:SAVE\|nama_wishlist\|nominal\|akun_ops\|buku_ops]` | Menyetor tabungan ke pot tabungan wishlist (alias: `NABUNG`, `DEPOSIT`, `TABUNG`) |
| `[CUCI:REALIZE\|nama_wishlist\|akun_ops\|nominal_beli_ops\|buku_ops]` | Mencairkan tabungan / menandai wishlist kebeli & sinkron `"Selesai"` di IdeKu |
| `[IDEKU:ADD\|Idea\|judul\|kategori\|prioritas\|catatan\|jalur]` | Menambah ide baru ke IdeKu |
| `[IDEKU:ADD\|Wishlist\|nama\|harga\|Belanja\|prioritas\|catatan]` | Menambah wishlist ke IdeKu & menyinkronkannya ke CuciMoney+ |
| `[IDEKU:STATUS\|id_atau_query\|status]` | Mengubah status ide/wishlist (`Belum`, `Proses`, `Parkir`, `Selesai`) + sinkron ke CuciMoney+ |
| `[IDEKU:EDIT\|id_atau_query\|judul\|kategori\|prioritas\|catatan\|jalur\|harga]` | Memperbarui detail ide/wishlist di IdeKu (alias: `UPDATE`) |
| `[IDEKU:ARCHIVE\|id_atau_query]` | Memarkir (`status = "Parkir"`) ide/wishlist tanpa menghapus data |
| `[IDEKU:MERGE\|sumber\|tujuan]` | Menggabungkan catatan item sumber ke tujuan dan memarkir item sumber |
| `[IDEKU:DEL\|id_atau_query]` | Menghapus ide/wishlist dari IdeKu |
| `[DAILYOS:HABIT\|nama\|kategori\|ikon]` | Menambah habit baru di Daily OS |
| `[DAILYOS:EDIT_HABIT\|id_atau_query\|nama\|kategori\|ikon\|hari_aktif_1_7]` | Mengubah detail & jadwal hari aktif habit (`1..7` atau `-`) dengan tetap menjaga riwayat log & checklist |
| `[DAILYOS:TODO\|judul\|priority\|YYYY-MM-DD]` | Menambah tugas to-do di Daily OS (`urgent`, `soon`, `normal`) |
| `[DAILYOS:CHECK\|id_atau_query]` / `[DAILYOS:CHECK\|id_atau_query\|item]` | Menandai habit/to-do (atau sub-task checklist tertentu) selesai hari ini |
| `[DAILYOS:UNCHECK\|id_atau_query]` / `[DAILYOS:UNCHECK\|id_atau_query\|item]` | Membatalkan centang habit/to-do atau sub-task tertentu |
| `[DAILYOS:EDIT_TODO\|id_atau_query\|judul\|priority\|deadline]` | Mengubah judul, prioritas, atau deadline to-do (`-` untuk hapus deadline) |
| `[DAILYOS:DEL_TODO\|id_atau_query]` | Menghapus to-do dari Daily OS |
| `[DAILYOS:ARCHIVE_HABIT\|id_atau_query]` / `[DAILYOS:DEL_HABIT\|id_atau_query]` | Mengarsipkan atau menghapus permanen habit |
| `[TTS:<lang>]...[/TTS]` / `[JA]...[/JA]` | Teks lisan bahasa target di akhir respons saat Bahasa TTS bukan `id`/`auto` |
| `[TTS_SEG:<lang>]...[/TTS_SEG]` | Penanda segmen bahasa asing inline pada mode tutor/dwibahasa |

---

## 4. Ekosistem Sub-App, Setelan, & Komponen UI

Seluruh overlay sub-app dibungkus pointer blocker di `MainActivity.kt` agar sentuhan tidak tembus ke `AppsHubScreen`, menggunakan `DateTimeFormatter` statis (`HUB_DATE_FMT` + kunci `remember` sempit di `AppsHubScreen.kt`), `ThreadLocal<NumberFormat>`, [`BoundedLruCache`](android/app/src/main/java/com/ecosystemku/assistant/data/local/BoundedLruCache.kt), dan `LazyColumn` ber-`key` stabil. State 5 modul diiris keluar dari `AsistenUiState` menjadi `StateFlow` terpisah ber-`SharingStarted.WhileSubscribed(5_000)` (`kronikWindowState`, `linkkuState`, `cuciMoneyState`, `idekuState`, `dailyOsState`, ditambah `dailyOsNotifTimes` untuk `SetelanTabHost`), dengan `CuciMoneyPrimaryDbBundle` bertipe kuat (tanpa `@Suppress("UNCHECKED_CAST")`) dan `SubAppSnapshotLoader` agar `AssistOverlayViewModel` tidak menjalankan observer modul secara eager. Ekspor/impor SAF 5 modul sub-app dipindahkan ke `SafFileIo` (`Dispatchers.IO`, aman `CancellationException`; di samping stream lokal di `HesychExtraSheets.kt`), sementara alokasi `Path`/`Brush` Canvas di-cache dengan `Modifier.drawWithCache`.

### 1. Daily OS (`dailyos/`)
* **Tabs (`DailyOsTab`):** `HABIT`, `TODO`, `STATS`, `AI` + tombol `SETTINGS` di Top Bar.
* **Fitur & Optimasi:** Habit tracker harian (sub-task & `activeDaysJson` + log riwayat per tanggal), To-Do mode `Daftar` & `Kalender` (`DailyOsTodoViewMode`: prioritas `urgent`/`soon`/`normal`, kalender bulanan, penjadwalan cepat, deadline, sub-task), statistik konsistensi (`DailyOsStatsTab.kt` dengan `drawWithCache`), notifikasi terjadwal (`DailyOsNotificationHelper`), serta 4 mode AI (`coach` teks biasa; `memory`, `parse_todo`, `recommend_todo` JSON). `DailyOsModels.kt` meng-*hoist* `DateTimeFormatter`/`Regex` dan memakai `earliestValidLogDate` untuk *early-exit* loop streak; `DailyOsDao.getMaxTodoSortOrder()` menghitung agregat langsung di SQLite; dan 3 mode JSON `DailyOsAiClient` memakai `DirectLlmClient.extractFirstValidJsonElement` + `coerceInputValues = true`.

### 2. CuciMoney+ (`cucimoney/`)
* **Tabs (`CuciTab`):** `BUKU`, `DOMPET`, `ANALISIS` (`ALL`, `EXPENSE`, `INCOME`, `BUDGET`), `TABUNGAN`, `LAINNYA`, dengan bottom bar terang + FAB `+` untuk Catat Transaksi (`Pengeluaran`, `Pemasukan`, `Transfer`).
* **Fitur & Visual:** Tema **Obsidian + Lime** dengan angka tabular (`tnum`), kartu dompet vektor bermerek (`CuciMoneyWalletCards.kt`: *SeaBank*, *DANA*, *GoPay*, *BNI*, *ShopeePay*, *Dana Cash*, plus *Lime Volt*/*Sky Ice*/*Obsidian Matte* via `cm_card_styles`), ikon vektor `Icons.Outlined.*` (`CuciMoneyIcons.kt`), grafik arus kas dual-spline 6 bulan & ring gauge *Master Budget* (`CuciMoneyCharts.kt`, `CuciMoneyTabsSecondary.kt`, dan `CuciMoneyWalletCards.kt` memakai `drawWithCache`), manajemen multi-buku/kategori/anggota, export CSV & backup/restore JSON, serta tabungan Wishlist (setor, cairkan/batalkan, **Uji Dampak 0-token** via `StressTestPreviewSheet`, & sinkron realisasi **IdeKu**).
* **Windowing & Kueri Terindeks (Opsi 1A):** Flow default per buku dibatasi 90 hari aktif (`observeTransactionsForBookSince`), sementara seluruh tampilan historis memakai kueri DAO penuh terindeks: `Buku`, `AccountDetailModal` (kurva global lintas-buku via `getTransactionsByAccountGlobalAndDateRange`), `Analisis` (`MONTH`/`YEAR`/`ALL`), `CategoryTransactionsModal`, `BudgetDetailSheet`, `SearchTransactionsModal`, `AllTransactionsSheet`, hitung global `Lainnya`/`CategoryModal`, guard pemuatan pasangan `transferPair` >90 hari (`getTransactionsByPair`), serta export/backup riwayat penuh.

### 3. IdeKu (`ideku/`)
* **Mode Tampilan (`IdekuViewMode`):** `GROUP`, `FLAT`, `GRID`.
* **Fitur:** Mengelola **Idea** (kategori, prioritas, catatan, jalur eksekusi, **Uji Kapasitas Proyek 0-Token**) dan **Wishlist** (harga, **Uji Dampak Beli 0-Token**, & sinkron dua arah `CuciWishlistEntity`), plus fitur AI **Perkaya** & **Breakdown Prompt** (`IdekuAiClient` membersihkan blok `<think>` dan hanya membuka *outer code fence* seimbang agar prosa serta blok bersarang tetap utuh).

### 4. Kronik (`kronik/`)
* **Fitur & Paginasi (Opsi 2A):** Jurnal pribadi (markdown/plain, pin, arsip, ekspor/impor JSON) dengan **pengelompokan Bab otomatis per 3 bulan** (`KronikHelpers.groupEntriesIntoChapters`: `Bab I, II, III...` lipat-buka), **paginasi kronologis per batas kuartal** (`observeVisibleDateMeta` + `observeVisibleEntriesFromDate` tanpa `pinned DESC`, penomoran global `Bab`/`Hal.` akurat di `Daftar Isi` & editor, tombol **"Muat bab lebih lama"**, serta `getVisibleEntries` tetap utuh untuk konteks Rem; *catatan:* entri bertanggal kosong atau yang diedit mundur melewati batas kuartal aktif baru muncul kembali setelah bab lama dimuat), **11 tema cover & kertas interaktif** (`KronikThemes.kt` dengan `drawWithCache` + `KronikCoverStore` + sinkron kontras system bar), serta **7 status mood** + deteksi mood AI otomatis (`KronikMoodClient` memakai `DirectLlmClient.unwrapThinkAndCodeFence`).

### 5. LinkKu (`linkku/`)
* **Fitur:** Pengelola bookmark dengan kategori, tag, auto-fetch judul & `og:image`/thumbnail YouTube (`LinkkuMetaClient`: `YOUTUBE_ID_REGEX` *hoisted*, guard redirect SSRF maks 3 hop, validasi `Content-Type` `image/*`, batas `4 MiB`, downsampling `inSampleSize` ke `512 px`, dan `LruCache` terbatasi `8 MiB`), serta **Mode Privat ber-PIN 4-digit** terenkripsi **PBKDF2 (100.000 iterasi) + AES-GCM** (`LinkkuCrypto`).

### 6. Hesych (`hesych/`)
* **Fitur:** Vault password terenkripsi AES-256-GCM + Argon2id/PBKDF2 + TOTP + deteksi kesehatan/breach (`HesychViewModel` berbagi pool `AppHttpClient`) + biometrik + perlindungan `FLAG_SECURE`, ditambah `HesychDecryptCache` untuk cache dekripsi vault inkremental di luar lock (`shouldCommit` + `@Volatile clearEpoch`, dibersihkan via `clear()` saat lock, ganti DEK, & `onCleared()`).

### 7. Setelan (`SetelanScreen.kt` & 6 Sub-Halaman Kategori)
Halaman utama `Hub` (`SetelanScreen.kt` + `SetelanBindings.kt` + `SetelanComponents.kt`) mengoordinasikan **Profil**, **Tampilan** (Mode Warna, Kostum — termasuk dialog *Kelola Kostum Impor* dengan deskripsi visual otomatis **LLM Vision** dari snapshot render Live2D, tombol **Analisis AI**, dan edit manual — plus Wallpaper manual), **Tentang**, serta **6 sub-halaman terpisah** (`BackHandler`):
* **`SetelanAiSuaraPage.kt` (AI & Suara):** Nama panggilan, endpoint & **Test Koneksi** LLM OpenAI-compatible dengan **2 Profil LLM generik (Mode Global Manual)** — **Profil Utama** (default & selalu dipakai tugas latar belakang seperti Memori, Otak Digital, Daily OS, IdeKu, Kronik, & fallback Cloud STT) serta **Profil Alternatif** opsional (khusus chat/Mode Telepon/Overlay dengan switch 1-tap di menu `...`), slot opsional **LLM Vision**, **Mode Tool Calling AI** (`Otomatis` / `Tool Native` / `Tag Teks`), **Panjang Respons (`max_tokens`)**, **Instruksi Gaya Tambahan** opsional (disisipkan di antara `BASE_PERSONA_PROMPT` dan `BASE_PROTOCOL_PROMPT`, maks `1.500` karakter, ikut Backup ZIP v3, protokol teknis tetap terkunci), konfigurasi terpadu **Suara Rem** (`Otomatis`, `ElevenLabs`, `Fish Audio`, `Lokal (Piper)`, `Klip Bawaan`) + **Bahasa TTS** & **Test Suara**, kartu **Model Suara Lokal (Offline Piper)** (impor ZIP ID maupun ID+EN, cek status, **Test Suara (ID)**, **Test Dwibahasa (ID+EN)**, hapus model), serta **Mode Telepon & TWS** (*Tetap Jalan Saat Layar Mati*, pilihan mikrofon TWS, STT Bawaan / Cloud Whisper).
* **`SetelanPanggungSuasanaPage.kt` (Panggung & Suasana):** Halaman khusus terpadu untuk 4 fitur suasana (`SetelanStageScheduleSection.kt` + `AmbientMixerSheet.kt`) — ringkasan status aktif, kontrol **Suara Alam (Ambient)** + tombol **Buka Mixer**, **Partikel Panggung** (10 efek + `Mati` & 3 kepadatan), serta **Jadwal Otomatis 4 Slot** (`Pagi`, `Siang`, `Sore`, `Malam`) untuk wallpaper, kostum (termasuk impor ZIP), dan partikel.
* **`SetelanSkillsPage.kt` (Keahlian & Referensi):** Kelola 7 skill bawaan, sinkron folder eksternal HP (`OpenDocumentTree`), serta buat/edit/hapus skill dan dokumen referensi Markdown internal.
* **`SetelanMemoriKgPage.kt` (Memori & Otak Digital):** Toggle *auto-learn memory*, **Pertanyaan Refleksi Ringan**, **Mode Keahlian Adaptif**, **Check-In Refleksi Mingguan** (*deep-link* ke Sesi Kenali Aku), kelola fakta (`MemoryManagerDialog` + badge `USANG`, filter status **`Semua`/`Aktif`/`Usang`**, menu aksi per kartu untuk **Edit Fakta** via `EditMemoryFactDialog`, **Tandai Usang / Pulihkan (Aktif)**, & konfirmasi hapus permanen fakta/rangkuman; `addManualMemory`/`editMemory`/`setMemoryDeprecated`/`deleteMemory`/`deleteSummary` memakai `refreshMemoryProfile(force = false)` agar editan manual tidak tertimpa diam-diam; `deleteKeys` ekstraktor memakai `exactKeyOnly = true` dan `[MEMORY:DEL]` memakai pencocokan `factKey` eksak atau batas kata unik lewat `resolveMemoryTargetForDeprecation`), edit bagian **Ringkasan Memori** (`manuallyEdited`, batas konsisten **1.200 karakter** `MemoryClient.MAX_PROFILE_SECTION_BODY_CHARS` + penghitung karakter, `getActiveMemories()` / `selectMemoriesForProfile` mengambil **60 fakta terbaru**, `parseProfileSections` memulihkan semua bagian utuh dari JSON terpotong, `DirectLlmClient.completeWithMeta` mendeteksi `finish_reason == "length"` agar ringkasan terpotong di-retry dengan `maxTokens = 4096` dan tidak menimpa ringkasan lama, serta `AssistOverlayViewModel` disamakan memakai `10` rangkuman terbaru dan *cooldown* 45 detik), serta akses [`KnowledgeGraphScreen`](android/app/src/main/java/com/ecosystemku/assistant/ui/kg/KnowledgeGraphScreen.kt) (kanvas pan/zoom/tap untuk skala 500–1.000 simpul dengan batas render terfilter 120 simpul, validasi **Benar/Salah/Sudah Berubah**, tombol **`Gabung`** via `MergeKgNodeDialog` → `mergeKgNodes`/`kgRepository.mergeNodes`, sinkronisasi `BehavioralSignalSync` yang otomatis mengarsipkan edge `behavioral_sync` basi & mengaktifkannya kembali bila sinyal muncul lagi tanpa menyentuh edge terkonfirmasi manual, pemadatan >90 hari *rolling window* **1.200 karakter** & dedupe via `mergeCompactedSummary`, **Sesi Kenali Aku**, **Uji Kemiripan 25 Skenario** via `SimilarityBenchmark`, & ekspor **Digital Twin JSON `rem-digital-twin-kg-v1`**).
* **`SetelanNotifIzinPage.kt` (Notifikasi & Izin):** Jadwal pengingat Daily OS (`DailyOsAlarmReceiver` + kartu notifikasi kustom `RemoteViews` `notif_rem_compact`/`notif_rem_expanded`), **Notifikasi Proaktif Lintas Modul** (`ProactiveCheckWorker` + `ProactiveEvaluator` 0-token setiap 4 jam, *Quiet Hours*, batas 2 notif/hari, `BootReceiver`), izin `POST_NOTIFICATIONS`, `READ_CALENDAR`, `ACCESS_COARSE_LOCATION`, pintasan **Asisten Digital Default**, toggle **Ketuk Asisten TWS → Mode Telepon**, dan izin optimasi baterai.
* **`SetelanBackupDataPage.kt` (Backup & Data):** Export/Import **Ecosystem ZIP v3** mode **Merge/Replace** (`EcosystemBackupRepository` termasuk dekripsi PIN LinkKu, `hesych.json`, `assistant/skills/`, `knowledge_graph.json`; arsip lama yang berisi `kontenku.json` diabaikan aman saat impor), serta **Cloud Backup Google Drive (`appDataFolder`)** manual & terjadwal (`CloudBackupWorker`, `GoogleDriveBackupClient`, enkripsi opsional passphrase **PBKDF2 + AES-256-GCM `REMC1`** via `CloudBackupCrypto` — memerlukan OAuth 2.0 Android Client ID dengan SHA-1 `rem-assistant.jks`).

### 9. Komponen UI Kustom & Catatan Font
* Komponen bersama di `ui/components/` (`RemAlertDialog`, `RemInputDialog`, `RemToastHost`/`RemFloatingToastPill` via `LocalRemToast` — termasuk varian **`compactLeft`** satu-centang di kiri panggung untuk notifikasi `Kostum · ...` agar tidak menutupi wajah Rem, `RemTimePickerDialog`, `RemDatePickerDialog`, `RemAvatar`, `RemFormattedText`, `RemMarkdownTableCard`, `RemFlowDiagramCard`, `RemArtifactPreview`) memakai foto profil Rem (`R.drawable.rem_chat_avatar`). `ListeningNowPlayingMiniBar` di tab Asisten memakai strip ramping 1 baris + garis progres `2 dp` + tombol **Next**, bisa digeser horizontal untuk *hide* sementara (musik tetap jalan), dan muncul lagi otomatis saat kembali ke tab Asisten, saat lagu baru dimulai, atau lewat ikon not musik kecil di header chat; `buildWriteFallbackReply` memakai kalimat natural untuk aksi musik/kostum/panggung.
* Tipografi (`ui/theme/Type.kt`) memakai `FontFamily.Serif` dan `FontFamily.SansSerif` bawaan Android agar langsung kompilasi. Jika ingin memakai font kustom (`DM Serif Display`, `DM Sans`, `Lora`), taruh file `.ttf` di `android/app/src/main/res/font/` lalu perbarui `Type.kt`.

---

## 5. Skema Database Android (Room v24 + FTS4)

`AssistantDatabase` (`version = 24`, `exportSchema = true`) mengelola **25 Entity standar**, **11 indeks sekunder B-tree (`@Index`)** di **6 tabel modul** (5 modul sub-app), serta **6 Entitas Virtual FTS4 (`@Fts4`)** dengan migrasi eksplisit `MIGRATION_1_2` hingga `MIGRATION_23_24` (yang menghapus tabel/FTS/indeks KontenKu & baris skill `kontenku-strategist` secara aman) beserta trigger sinkronisasi otomatis Room FTS4:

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
| **Hesych (Vault)** | `HesychItemEntity` | Item vault terenkripsi AES-256-GCM (`title`, `username`, `password`, `totpSecret`, `customFieldsJson`, metadata) |
| | `HesychHistoryEntity` | Riwayat password lama per item (maks 10 entri) |
| | `HesychMetaEntity` | Envelope kunci Argon2id/PBKDF2 (`pw_envelope`) & verifier vault |
| **Indeks FTS4 (sejak v22)** | `KronikFtsEntity` · `IdekuFtsEntity` · `ChatMessageFtsEntity` · `KgNodeFtsEntity` · `UserMemoryFtsEntity` · `SkillReferenceFtsEntity` | Tabel virtual SQLite FTS4 yang disinkronkan otomatis oleh trigger untuk kueri `MATCH` cepat lintas-arsip & referensi skill |

### Indeks Sekunder B-Tree (`MIGRATION_22_23` — `v23`)

| Tabel | Jumlah | Indeks (`@Index`) |
| --- | :---: | --- |
| `cuci_transactions` | 5 | `(bookId, date, createdAt)`, `(bookId, accountId, date)`, `(bookId, categoryId)`, `(transferPair)`, `(accountId)` |
| `cuci_master_budgets` | 1 | `(bookId, year, month)` |
| `dailyos_todos` | 1 | `(done, deadline, sortOrder)` |
| `kronik_entries` | 2 | `(isArchived, date)`, `(isArchived, pinned, date)` |
| `linkku_links` | 1 | `(isPrivate, ts)` |
| `ideku_ideas` | 1 | `(type, status)` |

*Kueri pendamping:* `DailyOsDao.getMaxTodoSortOrder()`, kueri riwayat penuh terindeks di `CuciMoneyDao` (`observeTransactionsForBookSince`, `getTransactionsByPair`, `getTransactionsByAccountGlobalAndDateRange`, `getTransactionsByBookCategoryAndDateRange`, `countTransactionsByCategoryAllBooks`, dsb.), serta paginasi kuartal di `KronikDao` (`observeVisibleDateMeta`, `observeVisibleEntriesFromDate`).

---

## 6. Struktur Proyek

```text
.
├── android/                           # Proyek Android Native (compileSdk 35, targetSdk 35, minSdk 26)
│   ├── gradle/libs.versions.toml      # Version catalog dependencies & plugins (AGP, Kotlin, Compose, Room, Media3)
│   ├── build.gradle.kts               # Konfigurasi plugin root Android
│   └── app/
│       ├── build.gradle.kts           # Jetpack Compose, Room + KSP, Media3 ExoPlayer, sherpa-onnx AAR, pdfbox-android
│       ├── rem-assistant.jks          # Keystore tetap debug/release agar update APK menimpa versi lama
│       └── src/
│           ├── androidTest/           # AssistantDatabaseMigrationTest (MigrationTestHelper + schemas)
│           ├── test/                  # 98 JVM unit tests
│           └── main/
│               ├── assets/ambient/    # 17 file audio alam bawaan (.ogg/.mp3) + SOUND_CREDITS.md
│               ├── assets/live2d/     # stage.html, stage.js, particles.js, particles/, vendor Cubism4/Pixi, model Maid & Swimsuit + 124 audio .mp3 (+ info.md)
│               ├── assets/skills/     # 7 skill markdown bawaan (cucimoney-financial-advisor, digital-twin-interviewer, future-stress-test, ideku-execution-strategist, kronik-reflection-therapist, rem-skill-architect, weekly-life-review)
│               └── java/com/ecosystemku/assistant/
│                   ├── EcosystemKuApp.kt & MainActivity.kt & CrashActivity.kt
│                   ├── assist/            # RemVoiceInteractionService (AssistCallLaunchPolicy), RemVoiceInteractionSessionService, RemVoiceInteractionSession, RemRecognitionService, & RemAssistTileService
│                   ├── data/audio/        # TtsAudioManager, CloudTtsPipeline, CallAudioRouter, CallAudioModes, CallBargeInMonitor, CallEarconPlayer, CallVadRecorder, RemCallService, RemCallAudioLoopController, RemMediaPlaybackService, RemMediaControllerHost, DocumentBookPlayer, DocumentSpeechPlanner, LocalMusicRepository, PlaybackSource, ListeningPlaybackActions, BookBookmarkStore, TtsProvider, ElevenLabsTtsProvider, FishAudioTtsProvider, TtsProviderRegistry, TtsEngineMode, IndonesianTtsNormalizer, InMemoryWavDataSource, LocalPiperModelStore, LocalPiperTtsEngine, LocalPiperOnnxMetadataHelper, AmbientAudioEngine, AmbientFadeHelper, AmbientModels, AmbientPlaybackController, AmbientPlaybackHelper, & AmbientPlaybackService
│                   ├── data/backup/       # EcosystemBackupRepository, CostumeBackupCodec, & SkillBackupCodec
│                   ├── data/cloud/        # CloudBackupModels, CloudBackupCrypto, GoogleDriveBackupClient, & CloudBackupWorker
│                   ├── data/hesych/       # HesychCrypto, HesychDecryptCache, HesychTotp, HesychPasswordGenerator, HesychHealth, HesychBreachChecker, HesychBiometric, HesychBackupCodec, & HesychVaultRepository
│                   ├── data/kg/           # KnowledgeGraphModels, KnowledgeGraphRepository, BehavioralSignalSync, & SimilarityBenchmark
│                   ├── data/local/        # AssistantDatabase (v24 + 11 indeks + FTS4), BoundedLruCache, ChatAttachmentStorage, ChatDocumentProcessor, PdfTextExtractor, ApiKeyStore, Entities, FtsEntities, & DAOs
│                   ├── data/network/      # AppHttpClient, ChatSseClient, CloudSttClient, VisionPayloadHelper, ToolCallingModels, ToolCallMapper, DirectLlmClient, MemoryClient, SseTagParser, UrlSafetyFilter, LinkkuMetaClient, DailyOsAiClient, IdekuAiClient, & KronikMoodClient
│                   ├── data/search/       # IndonesianQueryExpander & HybridSearchScorer
│                   ├── data/skills/       # RemSkillRegistry, SkillMarkdownParser, MarkdownReferenceChunker, SkillFileStore, SkillReferenceRetriever, ExternalSkillSyncManager, & SkillUiModels
│                   ├── device/            # AndroidDeviceBridge
│                   ├── domain/asisten/    # AsistenPipelineFactory, RemChatOrchestrator, RemEmotionalState, RemPromptBuilder, RemSessionStore, RemVoiceClipSelector, SubAppSnapshotLoader, CallSentenceSplitter, CallTurnEndpointHelper, ListeningCommandHelper, QuickMentionCommandExecutor, LocalArchiveSearchEngine, & RemActionDispatcher
│                   ├── domain/stresstest/ # FutureStressTestModels & FutureStressTestEngine
│                   ├── live2d/            # Live2DStageController, CostumeModels, CostumeStore, CostumeVisionDescriber, StageCommandResolver, StageParticleModels, StageScheduleModels, StageScheduleResolver, & StageWallpaperStorage
│                   ├── notifications/     # DailyOsNotificationHelper, DailyOsAlarmReceiver, ProactiveEvaluator, ProactiveCheckWorker, & BootReceiver
│                   ├── widgets/           # RemWidgetDataHelper, RemWidgetTheme, RemWidgetUpdater, RemWidgetActionReceiver, & RemWidgetProviders (6 Home Screen RemoteViews widgets)
│                   └── ui/
│                       ├── asisten/       # AsistenScreen, AmbientMixerSheet, RemCallScreen, RemVoiceInputDialog, ListeningPlayerSheet, MusicLibrarySheet, AsistenViewModel, AsistenCloudBackupDelegate, AsistenSubAppActions, AsistenProductivityActions, AsistenCuciMoneyActions, & AsistenLifeContentActions
│                       ├── assist/        # RemAssistOverlayActivity, AssistOverlaySheet, & AssistOverlayViewModel
│                       ├── apps/          # AppsHubScreen, SafFileIo, + modul terstruktur:
│                       │                  #   cucimoney/ (CuciMoneyScreen, CuciMoneyModels, CuciMoneyIcons, CuciMoneyWalletCards, CuciMoneyCharts, CuciMoneyTabsPrimary, CuciMoneyTabsSecondary, CuciMoneyTabungan, CuciMoneyAccountModals, CuciMoneyTransactionModal)
│                       │                  #   dailyos/   (DailyOsScreen, DailyOsModels, DailyOsHabitTab, DailyOsTodoTab, DailyOsStatsTab, DailyOsAiTab, DailyOsModals)
│                       │                  #   hesych/    (HesychScreen, HesychViewModel, HesychSheets, HesychExtraSheets)
│                       │                  #   ideku/     (IdekuScreen, IdekuModels, IdekuModals)
│                       │                  #   kronik/    (KronikScreen, KronikModels, KronikThemes, KronikSpreadView, KronikEditorView)
│                       │                  #   linkku/    (LinkkuScreen, LinkkuModels, LinkkuComponents, LinkkuDialogs)
│                       ├── components/    # ChatActionReceiptsCard, MentionCommandSuggestionsPopup, ReasoningEffortMenu, RemAlertDialog, RemArtifactPreview, RemAvatar, RemFlowDiagramCard, RemFormattedText, RemInputDialog, RemMarkdownTableCard, RemPickers, RemToast, & StressTestPreviewSheet
│                       ├── kg/            # KnowledgeGraphScreen
│                       ├── navigation/    # BottomNavBar
│                       ├── setelan/       # SetelanScreen (Hub) + SetelanBindings, SetelanComponents, SetelanAiSuaraPage, SetelanPanggungSuasanaPage, SetelanCostumeSection, SetelanStageScheduleSection, SetelanSkillsPage, SetelanMemoriKgPage, SetelanNotifIzinPage, SetelanBackupDataPage, SetelanMemoryDialogs, & SetelanCloudBackupDialog
│                       └── theme/         # Color, Theme, Type
├── docs/
│   ├── skills/marketing-consultant/   # Paket skill siap-unggah (INTERNAL): SKILL.md, PANDUAN-UPLOAD-DAN-FORMAT.md, & 8 file references/*.md (54 bagian)
│   └── superpowers/specs/             # Dokumen desain teknis & spesifikasi fitur
└── .github/workflows/
    └── android-apk.yml                # GitHub Actions CI: JDK 17, Android SDK 35, Gradle 8.9 -> Unit Tests + Debug APK
```

---

## 7. Android Studio, Signing, Build APK, & CI/CD

### Membuka & Build di Android Studio
1. Buka folder `android/` di **Android Studio** (*File → Open → pilih folder `android/`*).
2. Tunggu Gradle sync selesai (Android Studio akan mengunduh dependencies Compose, Room, OkHttp, Media3, WebKit, dan memverifikasi `sherpa-onnx` AAR).
3. Jalankan **Run ▶** pada emulator atau perangkat Android (`minSdk 26` / Android 8.0+, `compileSdk 35`, `targetSdk 35`).

### Signing & Update Tanpa Uninstall
* Build `debug` dan `release` memakai keystore tetap [`android/app/rem-assistant.jks`](android/app/rem-assistant.jks) (alias `rem`, `signingConfigs.fixed` di [`android/app/build.gradle.kts`](android/app/build.gradle.kts)). Signature APK konsisten di build lokal maupun GitHub Actions sehingga APK baru menimpa versi lama tanpa uninstall.
* **Syarat update in-place:** `applicationId` (`com.ecosystemku.assistant`) tetap, signature sama, dan `versionCode` tidak lebih rendah dari versi terpasang. *(Catatan: jika beralih dari APK lama dengan signature acak runner CI terdahulu, lakukan Export ZIP dulu lalu uninstall sekali sebelum memasang build bertanda `fixed`.)*

### Build via CLI & CI/CD
* **Lokal (Gradle 8.9 + JDK 17):**
  ```bash
  cd android
  gradle :app:assembleDebug --no-daemon --stacktrace
  ```
  Output APK: `android/app/build/outputs/apk/debug/app-debug.apk`.
* **GitHub Actions (`.github/workflows/android-apk.yml`):** Berjalan otomatis hanya pada `push` ke `main` (dan pemicu manual `workflow_dispatch`, tidak otomatis di feature branch/PR), menjalankan `gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon --stacktrace` dengan JDK 17 + Android SDK 35 + Gradle 8.9 + cache `sherpa-onnx-static-link-onnxruntime-1.12.20.aar`, lalu mengunggah artifact `Asisten-Rem-debug-apk` (retensi 30 hari). Workflow ini belum menjalankan `compileDebugAndroidTestKotlin` maupun `connectedAndroidTest`, sehingga `AssistantDatabaseMigrationTest` belum dieksekusi otomatis oleh CI.

---

## 8. Status Saat Ini & Pengujian Otomatis

### Ringkasan Status
* Pipeline AI standalone BYOK aktif penuh dengan SSE streaming, **2 Profil LLM generik (Mode Global Manual)**, **Instruksi Gaya Tambahan** opsional, Native Tool Calling auto-fallback, `ReasoningEffortPreset`, pembaca dokumen adaptif `.pdf`/`.md`/`.txt`/`.json`, Personal Knowledge Graph (Room v24 + 11 indeks B-tree + FTS4), **7 skill bawaan** + skill eksternal/internal + referensi FTS4, **6 modul produktivitas**, **124 klip suara bawaan**, Cloud TTS modular, **Piper VITS lokal dwibahasa (`ID + EN`, `ENCODING_PCM_16BIT`)**, layanan media latar `@listeningbook` & `@playmusic` + **4 pintas `@` 0-token** (`@ambient`, `@todo`, `@habit`, `@cuci` di chat & Overlay), **output chat interaktif** (`ChatActionReceiptsCard` + Undo, blok kode/draf dengan tombol `Salin`, tabel Markdown ringkas, diagram alur `flow`, kartu & viewer artifact **SVG/HTML** ala Claude, `SelectionContainer`, link klik-able), **Mode Telepon hands-free** (AEC barge-in + background TWS service + Cloud STT), Overlay Asisten Sistem, serta backup ZIP v3 + Google Drive.
* Tiga fase optimasi modul sub-app telah selesai di kode: indeks Room `v24` (migrasi bersih `MIGRATION_23_24` menghapus KontenKu) + `DailyOsDao.getMaxTodoSortOrder()`, `SubAppSnapshotLoader` + irisan 5 `StateFlow` `WhileSubscribed(5_000)` + `PromptTurnCache.invalidateSubAppContext()` (7 slot), hardening `LinkkuMetaClient` & AI client (`DailyOsAiClient`, `IdekuAiClient`, `KronikMoodClient`), `SafFileIo` (`Dispatchers.IO`), `drawWithCache`, `AppHttpClient` + `HesychDecryptCache`, pemecahan UI 4 modul (`cucimoney/`, `dailyos/`, `kronik/`, `linkku/`), windowing & kueri terindeks **CuciMoney+ (Opsi 1A)**, serta paginasi kuartal **Kronik (Opsi 2A)**.
* Pembaruan **Memori & Otak Digital** terbaru: perbaikan perlindungan `manuallyEdited` (`refreshMemoryProfile(force = false)`), penyelarasan batas 1.200 karakter & pemilihan 60 fakta terbaru untuk Ringkasan Memori, filter `Aktif`/`Usang` + Edit/Tandai Usang/Pulihkan + konfirmasi hapus di `MemoryManagerDialog`, tombol **`Gabung`** (`MergeKgNodeDialog`) di `KnowledgeGraphScreen`, pemangkasan edge `behavioral_sync` basi (+ auto-reaktivasi), dan *rolling window* 1.200 karakter di `mergeCompactedSummary`.
* Pembaruan **Relationship, Memori Jangka Panjang, & Sesi**: `Sikap Partner & Teman Curhat` (*listening-first*, jujur anti-menyanjung), `Suasana & Kedekatan` di akhir prompt (`mood carry-over` 45 menit, durasi kebersamaan nyata, larut malam, `hasDeepProfileContext` stabil), pelepasan `"curhat"` dari auto-load Kronik/CBT, aturan keuangan kondisional, ekstraksi memori berbukti (`shouldSkipExtraction`, `hasNonFactualFraming`, `confidence >= 0.72f`, `evidence`), `Ringkasan Memori` inkremental (`didRequestProfileSummarize`, `shouldAcceptAutoProfileUpdate`), `selectLayeredSummaries` (`5` ringkasan `[YYYY-MM]` dari `40`), window chat & compaction `16` pesan (re-compaction tiap `>= 2` pesan overflow baru, menjaga aturan sementara sesi), **Smart Auto-Rollover `>= 12 jam`** tanpa reset tengah malam, serta **Sumber Kebenaran & Anti-Mengarang** (modul live menang atas ringkasan/memori/chat lama/edge `[HISTORIS]`, wajib cek arsip saat klaim/janji dibantah, `doubt`/`angry` carry-over tidak ngotot pada fakta tak terverifikasi, `searchGraph` memberi catatan `[HISTORIS]`, dan `selectRecentDoneTodos` mengurutkan 5 To-Do selesai terbaru via `completedAt`).
* Pemecahan file berukuran besar yang masih tersisa (`AsistenScreen.kt`, `SseTagParser.kt`) bersifat opsional.
* **Widget Home Screen Native (`widgets/`):** 6 widget Android `AppWidgetProvider` berbasis `RemoteViews` (tanpa base64, tanpa WebView/Live2D, otomatis mengikuti tema Dark/Light `asisten_theme_mode` dan menyegarkan data saat `ON_STOP`, perubahan tema, perubahan `AmbientPlaybackController`, serta klik langsung lewat `RemWidgetActionReceiver`): **Planner Harian (`4×3`)**, **Jam & Suasana (`2×2` split-card)**, **Pintas & Ambient (`4×1` dua baris)**, **Saldo Ringkas (`2×2` CuciMoney+)**, **Ritme 7 Hari (`4×2` habit + Kronik)**, dan **Fokus Hari Ini (`4×3` To-Do + kontrol ambient)**. Tombol `@cuci`/`@todo`/`@habit` langsung membuka chat dengan prefiks terisi (`openChatWithPrefill`). Keempat potret statis transparan `512×512` (`widget_rem_calm.png`, `widget_rem_done.png`, `widget_rem_sleepy.png`, `widget_rem_focus.png`) sudah terpasang di `res/drawable-nodpi/`.

### Pengujian Otomatis (`98` JVM Unit Tests + `1` Instrumented Test)
> **Status verifikasi lokal:** Unit test baru dan uji migrasi SQL telah ditambahkan serta diverifikasi secara statis (keseimbangan delimiter, import, tipe, dan SQL). Karena `java`, `javac`, `gradle`, `kotlinc`, dan `ANDROID_HOME` tidak terpasang di lingkungan lokal ini, eksekusi penuh Gradle (`gradle :app:testDebugUnitTest :app:assembleDebug`) dan generasi skema KSP `24.json` **belum dijalankan secara lokal serta menunggu CI** (`.github/workflows/android-apk.yml` saat di-push/di-merge ke `main` atau dijalankan lewat `workflow_dispatch`).

* **JVM Unit Tests (`android/app/src/test/`, `isReturnDefaultValues = true`):**
  `AmbientModelsTest`, `AmbientPlaybackHelperTest`, `AndroidDeviceBridgeAppMatchTest`, `ApiKeyStoreLlmProfileTest`, `ApiKeyStoreTtsTest`, `AsistenUiHelpersTest`, `AssistCallLaunchPolicyTest`, `AssistantDatabaseMigrationSqlTest`, `BehavioralSignalSyncTest`, `BookBookmarkStoreTest`, `BoundedLruCacheTest`, `CallAudioPolicyTest`, `CallBargeInVadHelpersTest`, `CallEarconParserTest`, `CallSentenceSplitterTest`, `CallTurnEndpointHelperTest`, `ChatAttachmentsCodecTest`, `ChatContextTraceCodecTest`, `ChatDocumentProcessorTest`, `ChatDocumentToolTest`, `ChatSseClientTest`, `CloudBackupCryptoTest`, `CloudSttClientTest`, `CostumeBackupCodecTest`, `CostumeStoreTest`, `CostumeVisionDescriberTest`, `CuciMoneyBalanceTest`, `CuciMoneyHistoryAggregationTest`, `CuciMoneyIconsTest`, `DailyOsChecklistHelpersTest`, `DailyOsNotificationHelperTest`, `DailyOsStatsOptimizationTest`, `DailyOsTodoCalendarHelpersTest`, `DocumentBookPlayerHelpersTest`, `DocumentSpeechPlannerTest`, `EcosystemCostumeBackupTest`, `EcosystemSkillBackupTest`, `ExternalSkillReconcilerTest`, `FutureStressTestEngineTest`, `HesychBackupCodecTest`, `HesychBreachTest`, `HesychCryptoTest`, `HesychDecryptCacheTest`, `HesychHealthTest`, `HesychPasswordGeneratorTest`, `HesychTotpTest`, `HybridSearchScorerTest`, `IndonesianQueryExpanderTest`, `KnowledgeGraphModelsTest`, `KronikChaptersTest`, `LinkkuCryptoTest`, `LinkkuMetaClientHelpersTest`, `ListeningCommandHelperTest`, `LocalMusicSearchHelpersTest`, `LocalPiperAudioHelpersTest`, `LocalPiperModelStoreTest`, `LocalPiperOnnxMetadataHelperTest`, `MarkdownReferenceChunkerTest`, `MemoryClientParsingTest`, `MemoryNoiseFilterTest`, `ModuleAiClientsParsingTest`, `ProactiveEvaluatorTest`, `QuickMentionCommandParserTest`, `RemActionTargetResolutionTest`, `RemArtifactHelperTest`, `RemEmotionalStateTest`, `RemFlowParserTest`, `RemOrchestratorStatusTest`, `RemPromptBuilderCustomStyleTest`, `RemPromptBuilderOptimizationTest`, `RemPromptBuilderSkillTest`, `RemPromptBuilderStageContextTest`, `RemRichTextParserTest`, `RemSessionStoreTest`, `RemSkillRegistryTest`, `RemVoiceClipSelectorTest`, `RemWidgetDataHelperTest`, `SafFileIoTest`, `SimilarityBenchmarkTest`, `SkillFileStoreTest`, `SkillMarkdownParserTest`, `SkillReferenceRetrieverTest`, `SseTagParserSkillTest`, `SseTagParserTest`, `StageCommandResolverTest`, `StageParticleScheduleTest`, `StageScheduleResolverTest`, `StageWallpaperStorageTest`, `StressTestToolMappingTest`, `SubAppSliceHelpersTest`, `SubAppSnapshotLoaderTest`, `ToolCallMapperSkillTest`, `ToolCallMapperTest`, `TtsAudioHelpersTest`, `TtsAudioPolicyTest`, `UrlSafetyFilterTest`, `VisionPayloadHelperTest`, `VoiceTranscriptHelperTest`.
* **Instrumented Test (`android/app/src/androidTest/`):** `AssistantDatabaseMigrationTest` (`MigrationTestHelper` + `exportSchema = true`).
