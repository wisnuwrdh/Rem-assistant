# Ambient Sound Mixer (Fitur 4) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Menambahkan Ambient Sound Mixer 10 kanal ala *A Soft Murmur* (8 `.ogg` bawaan dari `rafaelmardojai/blanket`, 1 `brown_noise` prosedural, 1 slot impor `custom_music` untuk file MP3/OGG/M4A/WAV seperti Lyria 3) lengkap dengan **Mixes** (preset bawaan + kustom), **Timer *fade-out*** 15 detik terakhir, **ducking** saat Rem bicara, dan pause otomatis saat aplikasi ke background.

**Architecture:** State dan preset disimpan sebagai JSON di `SharedPreferences` (`asisten_prefs`) tanpa migrasi Room DB. Helper murni Kotlin (`AmbientModels.kt`, `AmbientFadeHelper.kt`) memuat definisi kanal, preset, codec JSON aman, hitung mundur timer, dan pengali *fade-out*/*ducking* agar mudah diuji JVM. `AmbientAudioEngine.kt` mengelola `MediaPlayer` lazy per kanal aktif dan 1 `AudioTrack` static loop untuk `brown_noise`. `AsistenViewModel` menghubungkan engine ke lifecycle foreground, `isSpeaking`, `isCallModeActive`, dan timer coroutine 1 detik. UI dibuka lewat tombol `Icons.Outlined.GraphicEq` di header sheet chat `AsistenScreen.kt` yang memunculkan `AmbientMixerSheet.kt`.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3 `ModalBottomSheet`), `MediaPlayer`, `AudioTrack`, `kotlinx.serialization`, `SharedPreferences`, JUnit 4.

**Spec:** [2026-12-20-ambient-mixer-design.md](file:///data/user/0/com.agy/files/Rem-assistant/docs/superpowers/specs/2026-12-20-ambient-mixer-design.md)

## Global Constraints

- `AssistantDatabase` tetap `version = 22`; tanpa dependency baru; tanpa modifikasi `RemMediaPlaybackService`.
- Foreground-only: berhenti/pause saat `ON_STOP` dan tidak menambah foreground service/notifikasi baru.
- 8 `.ogg` Blanket berada di `android/app/src/main/assets/ambient/` disertai `SOUND_CREDITS.md` (atribusi CC BY untuk `rain`, `storm`, `waves`).
- Layer dengan volume `0f` **tidak** memegang instance `MediaPlayer` / `AudioTrack`.
- Ducking `×0.30` saat `isSpeaking == true`, mute (`0f`) saat `isCallModeActive == true`.

## Review Focus

1. **JSON state / custom mix rusak di prefs:** `AmbientStateCodec.decode` harus mengembalikan default aman (semua volume `0f`, `isPlaying = false`) tanpa crash.
2. **File `custom_music` terhapus atau korup:** Engine gagal buka file tidak boleh crash; harus melewati kanal itu dengan aman dan memberi pesan/fallback bersih.
3. **Timer *fade-out* pada 15 detik terakhir:** Pengali volume harus tepat `1.0f` saat sisa `> 15` detik, turun linear ke `0.0f` saat sisa `0` detik, dan tidak pernah negatif atau `> 1.0f`.
4. **Master Play saat semua slider `0%`:** Tidak boleh memutar player hantu; sebaiknya tampilkan banner singkat atau otomatis menyalakan saat user menggeser slider `> 0%`.
5. **Konflik dengan TTS Rem & Mode Telepon & Background:** Tidak boleh terus bunyi saat `ON_STOP` atau menabrak suara panggilan di Mode Telepon.

---

### Task 1: Model Ambient, Preset, Codec, & Fade/Ducking Helper (TDD)

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/AmbientModels.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/AmbientFadeHelper.kt`
- Create: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/AmbientModelsTest.kt`

- [ ] **Step 1: Tulis unit test `AmbientModelsTest.kt`** (codec corrupt fallback, round-trip, clamp volume `0..1`, `fadeMultiplier` pada `>15s`, `7.5s`, `0s`, `-5s`, `duckMultiplier`, `effectiveGain`, `formatRemainingTimer`).
- [ ] **Step 2: Implementasikan `AmbientModels.kt` & `AmbientFadeHelper.kt`**.
- [ ] **Step 3: Commit Task 1.**

### Task 2: `AmbientAudioEngine.kt` (Lazy `MediaPlayer` + `AudioTrack` Brown Noise)

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/AmbientAudioEngine.kt`

- [ ] **Step 1: Implementasikan `AmbientAudioEngine(context: Context)`** dengan `updateState(active: Boolean, volumes: Map<String, Float>, customMusicFile: File?, gainMultiplier: Float)`, `releaseAll()`, lazy `MediaPlayer` per kanal aktif, seamless crossfaded 4-detik mono PCM `brown_noise` via `AudioTrack(MODE_STATIC)` + `setLoopPoints`, `runCatching` aman di tiap lifecycle player.
- [ ] **Step 2: Commit Task 2.**

### Task 3: Integrasi `AsistenViewModel.kt`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`

- [ ] **Step 1: Tambah `ambientState: AmbientUiState` di `AsistenUiState` dan engine `AmbientAudioEngine(application)`.**
- [ ] **Step 2: Tambah method publik:** `toggleAmbientPlaying()`, `setAmbientChannelVolume(channelId, volume)`, `applyAmbientPreset(preset)`, `saveCustomAmbientMix(name)`, `deleteCustomAmbientMix(id)`, `setAmbientTimerMinutes(minutes)`, `importCustomAmbientMusic(uri)`, `clearCustomAmbientMusic()`, `resetAmbientVolumes()`.
- [ ] **Step 3: Hubungkan ducking (`isSpeaking`), mute (`isCallModeActive`), pause/resume (`setForegroundActive`), dan release (`onCleared`).**
- [ ] **Step 4: Commit Task 3.**

### Task 4: UI `AmbientMixerSheet.kt`, Tombol di `AsistenScreen.kt`, Wiring `MainActivity.kt`, & `README.md`

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AmbientMixerSheet.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`
- Modify: `README.md`

- [ ] **Step 1: Buat `AmbientMixerSheet.kt`** (`ModalBottomSheet` ala *A Soft Murmur*: tombol Master Play/Pause, chip `Mixes`, chip `Timer` + sisa waktu live, 10 kartu kanal slider `0..100%`, kontrol impor/hapus di kanal `Musik Ambient`, dialog simpan mix kustom).
- [ ] **Step 2: Tambah tombol `Icons.Outlined.GraphicEq` di header sheet chat `AsistenScreen.kt` dan sambungkan dari `MainActivity.kt`.**
- [ ] **Step 3: Perbarui `README.md` (Ambient Sound Mixer + atribusi singkat Blanket).**
- [ ] **Step 4: Commit Task 4.**
