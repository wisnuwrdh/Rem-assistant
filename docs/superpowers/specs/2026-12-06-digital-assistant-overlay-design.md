# Design Spec: Asisten Digital Overlay & Peluncur Aplikasi/Sistem untuk Rem

**Tanggal:** 2026-12-06
**Status:** Siap Disetujui Pengguna

---

## 1. Tujuan & Latar Belakang

Saat ini Asisten Rem hanya bisa dipakai dengan membuka aplikasi penuh (`MainActivity`). Pengguna menginginkan pengalaman seperti Gemini di Android:

1. **Dipanggil cepat dari mana saja** lewat gesture sistem Android (**tekan tahan tombol Home** / gesture asisten digital default), plus cadangan **Quick Settings Tile** di panel notifikasi.
2. **Overlay kapsul ringkas ("Tanya Rem")** di atas aplikasi yang sedang dibuka: bisa ketik pesan, input suara (mic), lanjut ke Mode Telepon, atau membuka aplikasi Rem penuh — tanpa memuat panggung WebView Live2D agar muncul instan.
3. **Buka aplikasi terpasang & setelan sistem HP** melalui perintah obrolan atau suara (mis. *"buka WA Business"*, *"buka YouTube"*, *"buka setelan Wi-Fi"*).

### Non-Goals
- *Share screen* / tangkapan layar otomatis ke Vision LLM (ditunda ke iterasi berikutnya sesuai keputusan pengguna).
- Floating bubble permanen (`SYSTEM_ALERT_WINDOW`) atau hotword wake-word latar belakang (*"Hey Rem"*).
- Mengubah pengaturan sistem secara diam-diam tanpa membuka layar Setelan Android (dibatasi oleh kebijakan Android API 29+).

### Anti-Goals
- Memuat `WebViewLive2DStageController` di dalam overlay (menimbulkan jeda load WebGL dan beban memori GPU di atas aplikasi lain).
- Meminta izin luas `QUERY_ALL_PACKAGES` di `AndroidManifest.xml` (cukup deklarasi `<queries>` untuk intent `LAUNCHER`).
- Mencampuradukkan navigasi sub-app internal (`[OPEN:kronik|...]`) dengan peluncuran aplikasi Android eksternal (`[DEVICE:OPEN_APP|...]`).

---

## 2. Pendekatan Arsitektur yang Dipilih

### Opsi yang Dipertimbangkan
1. **Sistem Digital Assistant (`VoiceInteractionService` + `ACTION_ASSIST` Activity transparan) + Quick Settings Tile *(Dipilih)***
   - Mendukung pemanggilan langsung lewat gesture tahan tombol Home dan membuat **Asisten Rem** muncul di menu sistem *"Aplikasi asisten digital default"*, tanpa izin `SYSTEM_ALERT_WINDOW` maupun foreground service terus-menerus.
2. **Floating Bubble Permanen (`SYSTEM_ALERT_WINDOW`)**
   - Ditolak karena butuh izin khusus overlay + foreground service permanen dan bubble dapat mengganggu layar saat memakai aplikasi lain.
3. **Widget Home Screen + Quick Settings Tile saja**
   - Ditolak karena tidak dapat dipanggil lewat tahan tombol Home dari dalam aplikasi lain.

### Alur Komponen Tingkat Tinggi

```text
[Tekan Tahan Home] ──► RemVoiceInteractionService / RemVoiceInteractionSession
        │                     │ (onShow: luncurkan overlay & tutup window sesi kosong)
        ▼                     ▼
[Intent ACTION_ASSIST] ──► RemAssistOverlayActivity (Activity transparan, taskAffinity="")
[Quick Settings Tile]  ──►       │
                                 ├─► AssistOverlaySheet (Kapsul "Tanya Rem" + Respon Ringkas)
                                 ├─► RemChatOrchestrator (tanpa WebView Live2D, audio aktif sesuai Mute)
                                 └─► AndroidDeviceBridge (OpenAppPackage / OpenSystemSettings / Alarm / dll.)
```

---

## 3. Spesifikasi Detail per Komponen

### A. Registrasi Asisten Digital Sistem (`assist/`)
1. **`AndroidManifest.xml`:**
   - Tambahkan service `RemVoiceInteractionService` dengan `android:permission="android.permission.BIND_VOICE_INTERACTION"` dan intent filter `android.service.voice.VoiceInteractionService`, serta `<meta-data android:name="android.voice_interaction" android:resource="@xml/rem_voice_interaction" />`.
   - Tambahkan `RemVoiceInteractionSessionService` dengan `android:permission="android.permission.BIND_VOICE_INTERACTION"`.
   - Tambahkan `RemAssistOverlayActivity` (`android:exported="true"`, `android:launchMode="singleTask"`, `android:excludeFromRecents="true"`, `android:taskAffinity=""`, `android:windowSoftInputMode="adjustResize"`, theme `Theme.EcosystemKu.AssistOverlay`) dengan intent filter `android.intent.action.ASSIST` + `android.intent.category.DEFAULT`.
   - Tambahkan `RemAssistTileService` (`android:permission="android.permission.BIND_QUICK_SETTINGS_TILE"`, `android:exported="true"`, label `"Tanya Rem"`, ikon `@drawable/ic_notif_rem`) dengan intent filter `android.service.quicksettings.action.QS_TILE`.
   - Tambahkan blok `<queries>` untuk menemukan aplikasi terpasang yang punya launcher:
     ```xml
     <intent>
         <action android:name="android.intent.action.MAIN" />
         <category android:name="android.intent.category.LAUNCHER" />
     </intent>
     ```
2. **`res/xml/rem_voice_interaction.xml`:**
   - Menunjuk `sessionService` ke `RemVoiceInteractionSessionService` dengan `android:supportsAssist="true"`.
3. **Perilaku `RemVoiceInteractionSession`:**
   - Saat `onShow(args, showFlags)` dipanggil oleh sistem Android, langsung luncurkan `RemAssistOverlayActivity` dengan `FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_CLEAR_TOP or FLAG_ACTIVITY_SINGLE_TOP`, lalu panggil `hide()` / `finish()` pada sesi sistem agar input Compose, `imePadding`, dan `ActivityResultLauncher` (izin mikrofon / speech recognizer) berjalan normal di semua OEM Android (termasuk FuntouchOS/OriginOS).
4. **Theme Transparan (`res/values/themes.xml`):**
   - `Theme.EcosystemKu.AssistOverlay` turunan `android:Theme.Material.NoActionBar` dengan `windowIsTranslucent = true`, `windowBackground = @android:color/transparent`, `backgroundDimEnabled = true`, `backgroundDimAmount = 0.45f`, `statusBarColor = transparent`, `navigationBarColor = transparent`.

### B. UI, Audio, & Siklus Hidup Overlay (`RemAssistOverlayActivity` & `AssistOverlaySheet`)
1. **Tampilan (`EcosystemKuTheme` mengikuti `themeMode` tersimpan):**
   - Scrim transparan memenuhi layar; ketuk area luar sheet atau tekan Back menutup overlay (`finish()`).
   - Bagian bawah (`imePadding()` + `navigationBarsPadding()`):
     - **Kartu Jawaban Ringkas** *(tampil hanya saat ada respons/thinking/error)*: avatar Rem, teks jawaban/streaming (maks tinggi ~240dp scrollable), chip `[CHOICES:...]` bila ada, serta banner aksi/status singkat.
     - **Baris Chip Cepat** di atas kapsul: `"Terbaru"` (memuat 1–2 giliran terakhir dari sesi aktif ke kartu overlay) dan `"Buka Rem"` (membuka `MainActivity` dan menutup overlay).
     - **Kapsul Input `"Tanya Rem..."`**:
       - Tombol `+` (lampirkan gambar dari galeri/kamera atau mulai obrolan baru di sesi aktif).
       - Kolom ketik dengan placeholder `"Tanya Rem..."`.
       - Saat kosong: tombol **Mic** (membuka `RemVoiceInputDialog` / STT `id-ID`) dan tombol **Call** (membuka `MainActivity` dengan `EXTRA_LAUNCH_ACTION = "start_call"` untuk langsung masuk ke `RemCallScreen`, setelah cek izin `RECORD_AUDIO`).
       - Saat ada teks/lampiran (atau sedang berpikir): tombol **Kirim** / **Stop**.
2. **Audio TTS, Persistensi, & Auto-Dismiss:**
   - **Suara di Overlay:** Overlay **tetap bersuara** (Cloud TTS & voice clip) mengikuti preferensi `isMuted` / `isVoiceClipMuted` pengguna, terpisah dari status visibilitas panggung Live2D. Untuk ini, tambahkan flag terpisah `allowVoiceWhenStageHidden` / pisahkan `isChatAudioSuppressed` khusus mode *"Chat Aja"* di `MainActivity` vs overlay agar `"Chat Aja"` di aplikasi utama tetap senyap sementara overlay bisa bersuara.
   - **Pemisahan dari WebView:** Overlay **tidak** membuat atau menyentuh `WebViewLive2DStageController`.
   - **Persistensi Sesi:** Pesan dari overlay disimpan ke **sesi aktif yang sama** di `AssistantDatabase` (mengikuti aturan auto-rollover sesi ≥ 5 jam / ganti hari seperti `AsistenViewModel`), sehingga riwayat langsung sinkron saat `MainActivity` dibuka.
   - **Siklus Hidup & Auto-Dismiss:**
     - Saat overlay memicu peluncuran eksternal (`OpenAppPackage`, `OpenSystemSettings`, `OpenUrl`, `SetAlarm`, `SetTimer`, `AddCalendarEvent`, `ShareText`) dan intent berhasil dijalankan, lewati pemutaran TTS panjang (agar tidak terpotong di tengah kalimat) lalu **tutup overlay otomatis (`finish()`)** supaya layar langsung bersih menuju aplikasi tujuan.
     - Saat overlay berpindah ke `MainActivity` (`"Buka Rem"`, tombol *Call*, atau `[OPEN:subapp]` internal), hentikan audio overlay dan `finish()`.
     - Di `onStop()` / `onDestroy()` (mis. ketuk luar, tekan Back, atau app switch), hentikan pemutaran TTS aktif (`TtsAudioManager.stop()`) dan batalkan `streamJob` yang masih berjalan.
   - `MainActivity` menangani `EXTRA_LAUNCH_ACTION = "start_call"` (menuju tab Asisten dan memicu `startCallMode()`) serta `"open_asisten"` (menutup sub-app overlay dan pindah ke tab Asisten).

### C. Peluncur Aplikasi Terpasang & Setelan Sistem (`AndroidDeviceBridge` + Protokol Chat)
1. **`AndroidDeviceBridge.kt`:**
   - Tambah event baru pada `DeviceActionEvent`:
     - `data class OpenAppPackage(val packageName: String, val appLabel: String) : DeviceActionEvent`
     - `data class OpenSystemSettings(val target: String) : DeviceActionEvent`
   - **`resolveInstalledApp(context, appQuery)`:**
     - Mengambil daftar aplikasi ber-launcher lewat `PackageManager.queryIntentActivities` (`ACTION_MAIN` + `CATEGORY_LAUNCHER`, tanpa diri sendiri `context.packageName`).
     - Normalisasi nama aplikasi & alias umum (mis. `"wa"` -> WhatsApp, `"yt"` -> YouTube, `"ig"` -> Instagram, `"tele"` -> Telegram, `"kamera"` -> Camera, `"galeri"` -> Gallery/Photos, `"kalkulator"` -> Calculator, `"play store"` -> Play Store, `"setelan"` -> Settings).
     - Pencocokan bertingkat: exact match -> startsWith -> word/substring match, mengembalikan `TargetResolution<InstalledAppInfo>` (`Found`, `Ambiguous`, `NotFound`).
     - Saat `Found`, `executeAction` menjalankan `pm.getLaunchIntentForPackage(packageName)` dengan `FLAG_ACTIVITY_NEW_TASK` dan mengembalikan status sukses peluncuran eksternal agar overlay bisa `finish()`.
   - **`listLaunchableApps(context, query)`:**
     - Helper baca daftar aplikasi launcher terpasang (difilter `query` bila ada, maks 25 item) untuk dipanggil melalui `[SEARCH:device|apps ...]`.
   - **`openSystemSettings(context, target)`:**
     - Memetakan kata kunci ke `android.provider.Settings`:
       - `wifi` / `internet` -> `Settings.ACTION_WIFI_SETTINGS`
       - `bluetooth` -> `Settings.ACTION_BLUETOOTH_SETTINGS`
       - `lokasi` / `location` -> `Settings.ACTION_LOCATION_SOURCE_SETTINGS`
       - `baterai` / `battery` -> `Settings.ACTION_BATTERY_SAVER_SETTINGS` (fallback `ACTION_SETTINGS`)
       - `suara` / `sound` -> `Settings.ACTION_SOUND_SETTINGS`
       - `tampilan` / `display` -> `Settings.ACTION_DISPLAY_SETTINGS`
       - `notifikasi` -> `Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS` / `ACTION_APP_NOTIFICATION_SETTINGS`
       - `penyimpanan` / `storage` -> `Settings.ACTION_INTERNAL_STORAGE_SETTINGS`
       - `aplikasi` / `apps` -> `Settings.ACTION_APPLICATION_SETTINGS`
       - `asisten` / `assistant` / `voice` -> `Settings.ACTION_VOICE_INPUT_SETTINGS`
       - `keamanan` / `security` -> `Settings.ACTION_SECURITY_SETTINGS`
       - Default / tidak spesifik -> `Settings.ACTION_SETTINGS`
     - Menjalankan intent dengan `FLAG_ACTIVITY_NEW_TASK` dan fallback ke `Settings.ACTION_SETTINGS` bila OEM melempar `ActivityNotFoundException`.
2. **Protokol Tag, Tool Calling, Search, & Prompt:**
   - **`SseTagParser`:** Tambah `DeviceChatAction.OpenApp(appQuery)` (`[DEVICE:OPEN_APP|nama_app]`, alias `LAUNCH_APP`, `BUKA_APP`, `APP`) dan `DeviceChatAction.OpenSettings(target)` (`[DEVICE:OPEN_SETTINGS|bagian]`, alias `SETTINGS`, `SETELAN`, `BUKA_SETELAN`).
   - **`ToolCallingModels` (`device_action`) & `ToolCallMapper`:** Tambah `"open_app"` dan `"open_settings"` ke enum `action`, serta properti `"app_name"` (juga menerima `"target"`/`"title"`).
   - **`RemActionDispatcher`:** Memanggil `AndroidDeviceBridge.resolveInstalledApp(appContext, act.appQuery)` secara sinkron di `dispatch()`:
     - `Found`: emit `DeviceActionEvent.OpenAppPackage(pkg, label)` dan tambahkan ke `executedSummaries`.
     - `Ambiguous`: tambahkan ke `ambiguousHints` (sama seperti modul lain) agar `RemChatOrchestrator` meminta klarifikasi / `[CHOICES:single|...]` ke pengguna, bukan mengklaim app sudah dibuka.
     - `NotFound`: laporkan target tidak ditemukan agar Rem jujur ke pengguna dan dapat menyarankan `[SEARCH:device|apps]`.
   - **`LocalArchiveSearchEngine` (`scope = "device"`):** Tambah cabang `"apps"` / `"aplikasi"` yang memanggil `AndroidDeviceBridge.listLaunchableApps`.
   - **`RemPromptBuilder`:** Dokumentasikan `[DEVICE:OPEN_APP|...]` dan `[DEVICE:OPEN_SETTINGS|...]` di `BASE_SYSTEM_PROMPT` serta tegaskan perbedaan dengan `[OPEN:nama_subapp]`.

### D. Pintasan di Setelan (`SetelanScreen.kt`)
- Di halaman **Setelan → Notifikasi & Izin → Akses Perangkat**, tambahkan baris **Asisten Digital Default** dengan penjelasan singkat (*"Atur Asisten Rem agar muncul saat menekan tahan tombol Home"*) dan tombol **Atur** yang memanggil `AndroidDeviceBridge.openSystemSettings(context, "assistant")`.

---

## 4. Yang Diserahkan ke Implementer
- Detail refactoring berbagi `RemChatOrchestrator` / `ActionWishlistCallbacks` / `ChatDao` antara `AsistenViewModel` dan `AssistOverlayViewModel` (atau host bersama di level `Application`/repository) agar tidak menduplikasi kode orkestrasi.
- Penyesuaian minor layout animasi slide-up / elevasi kartu di `AssistOverlaySheet`.
- Penulisan unit test untuk pencocokan nama aplikasi (`AndroidDeviceBridge` app-matching logic), parsing `[DEVICE:OPEN_APP]` & `[DEVICE:OPEN_SETTINGS]` di `SseTagParserTest`, dan mapping `ToolCallMapperTest`.
