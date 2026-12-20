# Desain Ambient Sound Mixer (Fitur 4 — ala *A Soft Murmur*)

- **Tanggal:** 2026-12-20
- **Status:** Disetujui user (bundel `.ogg` Blanket, foreground-only)
- **Ukuran:** Menengah (tidak menyentuh skema Room DB `v22`, tidak menambah dependency, tanpa foreground service latar belakang; +~10,5 MB aset `.ogg` bawaan)
- **Konteks Roadmap:** Tahap 4 dari 4 fitur suasana (1. Jadwal Wallpaper, 2. Jadwal Kostum, 3. Partikel Stage sudah live di `main` `f483968`).

---

## 1. Tujuan & Alasan

User ingin suasana audio alam berlapis ala *A Soft Murmur* (`asoftmurmur.com`) di dalam aplikasi Rem: bisa menggabungkan beberapa suara sekaligus dengan slider volume masing-masing, menyimpan/memilih **Mixes (Preset)**, dan memasang **Timer Tidur (*fade-out*)** agar suara mengecil perlahan sebelum berhenti.

Keputusan user:
- **Bundle langsung ke APK:** memakai 8 file `.ogg` seamless loop terverifikasi dari [`rafaelmardojai/blanket`](https://github.com/rafaelmardojai/blanket) + `SOUND_CREDITS.md` (kredit CC BY untuk `rain`, `storm`, `waves`).
- **Foreground-only:** cukup berbunyi selama aplikasi Rem sedang dibuka (tidak perlu layanan latar / notifikasi permanen).

---

## 2. Daftar 10 Kanal Mixer

| ID | Nama | Sumber | Lisensi / Ukuran |
| --- | --- | --- | --- |
| `rain` | Hujan | `assets/ambient/rain.ogg` | CC BY (~3,0 MB) |
| `storm` | Petir | `assets/ambient/storm.ogg` | CC BY (~475 KB) |
| `waves` | Ombak | `assets/ambient/waves.ogg` | CC BY (~2,7 MB) |
| `wind` | Angin | `assets/ambient/wind.ogg` | CC0 (~283 KB) |
| `birds` | Burung | `assets/ambient/birds.ogg` | CC0 (~2,9 MB) |
| `crickets` | Jangkrik | `assets/ambient/summer-night.ogg` | Public Domain (~599 KB) |
| `fireplace` | Api Unggun | `assets/ambient/fireplace.ogg` | Public Domain (~317 KB) |
| `coffee_shop` | Kafe | `assets/ambient/coffee-shop.ogg` | Public Domain (~259 KB) |
| `brown_noise` | Soft Noise | Prosedural `AudioTrack` PCM `MODE_STATIC` | Buatan kode (0 KB) |
| `custom_music` | Musik Ambient | Impor user `.mp3`/`.ogg`/`.m4a`/`.wav` (mis. **Lyria 3**) di `filesDir/ambient_custom/` | User asset (0 KB bawaan) |

---

## 3. Perilaku & Arsitektur

- **Lazy Player Lifecycle (`AmbientAudioEngine.kt`):**
  - `MediaPlayer` hanya dibuat untuk kanal dengan `volume > 0f` saat master `isPlaying == true` dan app foreground; langsung di-release saat volume turun ke `0f`, di-pause, timer habis, atau app masuk `ON_STOP`.
  - `brown_noise` memakai buffer PCM mono `22050 Hz` 4 detik ber-crossfade halus di `AudioTrack` (`MODE_STATIC`, `setLoopPoints`) sehingga hampir 0% CPU saat berputar.
  - Tidak mengambil `AUDIOFOCUS_GAIN` eksklusif agar tidak mematikan musik/TTS Rem secara kasar; volume tetap terpisah dan halus.
- **Ducking otomatis:** saat `audioManager.isSpeaking` `true`, volume ambient diturunkan halus (`×0.30`); saat `isCallModeActive` `true`, ambient di-senyapkan (`0f`); kembali normal saat selesai.
- **Foreground-only:** saat `setForegroundActive(false)` (`ON_STOP`), semua player di-pause/release dan hitung mundur timer dihentikan sementara; saat `ON_START`, jika `isPlaying == true`, suara aktif & timer dilanjutkan dengan rapi.
- **Timer *fade-out*:** preset `Off`, `15 mnt`, `30 mnt`, `45 mnt`, `60 mnt`. Pada **15 detik terakhir**, pengali volume turun linear `1.0f → 0.0f` (`AmbientFadeHelper.fadeMultiplier`). Saat sisa waktu mencapai `0`, `isPlaying` otomatis menjadi `false` dan semua player di-release.
- **Mixes (Preset):**
  - 4 preset bawaan (tidak bisa dihapus): **Hujan Malam**, **Pagi Hutan**, **Pantai Tenang**, **Fokus Kafe**.
  - User bisa menyimpan kombinasi aktif saat ini sebagai Mix kustom (di `SharedPreferences` JSON `asisten_ambient_state_json`) dan menghapusnya.
- **Musik Ambient Kustom (`custom_music`):** impor melalui `ActivityResultContracts.GetContent()` (`audio/*`), disalin ke `filesDir/ambient_custom/custom_<ts>.<ext>` (hapus file lama), dan bisa dihapus kembali.
- **Entry Point & UI (`AmbientMixerSheet.kt`):**
  - Tombol ikon `Icons.Outlined.GraphicEq` di header sheet chat `AsistenScreen.kt` (berwarna `AccentBlue` saat sedang memutar, `TextMuted` saat mati).
  - Membuka `ModalBottomSheet` gelap-elegan terinspirasi *A Soft Murmur*: kontrol atas (**Play/Pause**, **Mixes**, **Timer** + indikator hitung mundur), diikuti kartu slider 0–100% per kanal + tombol impor/hapus di kartu `Musik Ambient`.

---

## 4. Yang Tidak Termasuk (Non-Goals)
- Background playback saat layar mati / notifikasi lock-screen.
- Mengganti `RemMediaPlaybackService` (`@playmusic` / `@listeningbook`).
- Migrasi Room DB `v22` atau dependency library baru.
- Sync audio impor ke Backup ZIP / Cloud Backup pada tahap ini.
