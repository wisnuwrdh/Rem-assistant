# Desain Fitur Partikel Panggung Rem (Manual & Jadwal 4 Slot)

- **Tanggal:** 2026-12-20
- **Status:** Menunggu review & persetujuan user
- **Ukuran:** Perubahan kecil–menengah (tidak menyentuh skema Room DB `v22`, tidak menambah dependency, menambah 1 aset `particles_4x4.png` ~574 KB)
- **Konteks Roadmap:** Tahap 3 dari 4 fitur suasana (1 & 2 sudah di branch `feat/stage-schedule`; 4: Ambient Sound Mixer dirancang terpisah setelah tahap ini).

---

## 1. Tujuan & Alasan

User ingin panggung Live2D Rem terasa lebih hidup dengan efek partikel visual (hujan, salju, bunga sakura, daun, kunang-kunang, dll.) menggunakan sprite sheet kustom `4×4` transparan (`1024×1024` RGBA, ~574 KB) yang sudah disiapkan user. Efek ini harus bisa:
- Dipilih secara **manual** kapan saja beserta tingkat kepadatannya (`Tipis` / `Sedang` / `Lebat`).
- Diaktifkan **otomatis mengikuti jadwal 4 slot** (`Pagi` / `Siang` / `Sore` / `Malam`) menggunakan pondasi jadwal yang sudah dibangun di `feat/stage-schedule`.
- Tetap ringan, hemat baterai, dan tidak mengganggu interaksi sentuh maupun wajah Rem.

---

## 2. Goals, Non-Goals, & Anti-Goals

### Goals
1. **10 efek partikel + `Mati` (`none`):**
   - `sakura` (kelopak `(0,0)`, `(1,0)` + sesekali bunga utuh `(2,0)`)
   - `leaves` (daun hijau `(3,0)`)
   - `autumn` (daun maple `(3,3)`)
   - `rain` (garis hujan miring halus digambar prosedural via Canvas 2D + tetesan air `(2,1)`)
   - `snow` (kristal salju `(0,1)` + bulir lembut `(1,1)`)
   - `bubbles` (gelembung sabun `(3,1)` naik pelan dari bawah)
   - `fireflies` (orb keemasan `(0,2)` melayang & berkedip lembut)
   - `embers` (bara oranye-emas `(1,2)` naik perlahan)
   - `sparkles` (bintang 4 sudut emas `(2,2)` & biru es `(3,2)` berkilau muncul-pudar)
   - `bokeh` (orb bokeh emas `(0,3)`, biru es `(1,3)`, & cincin tipis `(2,3)` melayang di belakang)
2. **Kepadatan global:** `Tipis` (`low`), `Sedang` (`medium`, default), `Lebat` (`high`).
3. **Manual + Jadwal 4 slot:** Toggle `Ganti Partikel Otomatis` terpisah dari toggle wallpaper & kostum; setiap slot memiliki `particleEffect: String?` (`null` = ikuti manual). Default rekomendasi saat jadwal baru: `Pagi -> sakura`, `Siang -> none`, `Sore -> autumn`, `Malam -> fireflies`.
4. **Efek kedalaman (*depth*):** Dua `<canvas>` 2D terpisah (`pointer-events: none`):
   - `#stage-particles-back` (`z-index: 1`, di belakang Rem & di atas `#stage-bg-dim`).
   - `#stage-particles-front` (`z-index: 3`, di depan Rem dengan jumlah sedikit ~20–25% & opacity lebih lembut agar tidak menutupi wajah).
   *(Khusus `bokeh`, 100% di belakang Rem.)*
5. **Override manual & hemat baterai:** Override manual saat jadwal ON bertahan sampai batas slot berikutnya (sama seperti wallpaper & kostum). Animasi partikel otomatis ikut berhenti/jalan sesuai `StageAPI.pause()` / `resume()` dan `visibilitychange`.

### Non-Goals
- Efek petir/kilat layar & suara hujan (masuk Tahap 4: Ambient Sound Mixer).
- Menggabungkan beberapa efek partikel sekaligus dalam satu waktu.
- Menambah kepadatan berbeda per slot waktu (tetap satu pengaturan global).
- Efek fisika berat atau interaksi sentuh terhadap partikel.

### Anti-Goals
- **Menyentuh pipeline WebGL Live2D:** Tidak merender partikel di dalam scene PixiJS `stage.js` yang bisa mengganggu reload kostum atau memicu `webglcontextlost`.
- **Menutupi wajah / menghalangi sentuhan:** Tidak memakai `pointer-events: auto` atau opacity penuh di layer depan.
- **Animasi berjalan saat tersembunyi:** Tidak membiarkan `requestAnimationFrame` terus berjalan saat tab pindah, panggung disembunyikan, atau aplikasi di background.

---

## 3. Pendekatan yang Dipertimbangkan

1. **Canvas 2D Overlay Terpisah (`particles.js`) + `particles_4x4.png` *(Dipilih)***
   - Memotong 16 sel langsung dari 1 sprite sheet `./particles/particles_4x4.png` (256×256 per sel) memakai `ctx.drawImage`.
   - Terpisah penuh dari logika PixiJS di `stage.js`; `stage.js` hanya meneruskan panggilan `pause/resume`.
   - Mendukung `StageAPI.setParticle(effect, density)`.
   - *Trade-off:* sangat stabil, nol risiko bug WebGL, ~574 KB aset tunggal, performa halus di HP Android.
2. **Render di dalam scene PixiJS WebGL (`stage.js`)**
   - *Alasan ditolak:* memperumit `stage.js` (~1.075 baris), rawan bentrok urutan layer saat `loadCostumeModel` membongkar/memasang ulang model, dan menambah tekanan memori tekstur WebGL.

---

## 4. Rincian Desain

### A. Aset & WebView (`android/app/src/main/assets/live2d/`)
- Salin sprite sheet user ke `android/app/src/main/assets/live2d/particles/particles_4x4.png`.
- `stage.html`: tambah `<canvas id="stage-particles-back">` (`z-index: 1`) dan `<canvas id="stage-particles-front">` (`z-index: 3`), naikkan `#live2d-canvas` tetap di `z-index: 2`, `#stage-bg-dim` tetap `z-index: 1` (sehingga urutan DOM + z-index: `#stage-bg` `0` → `#stage-bg-dim` `1` → `#stage-particles-back` `2` → `#live2d-canvas` `3` → `#stage-particles-front` `4`), lalu muat `<script src="./particles.js"></script>` sebelum `stage.js`.
- `particles.js`:
  - Ekspos `window.ParticleEngine = { setConfig(effect, density), pause(), resume(), resize() }`.
  - Pakai DPR dibatasi `Math.min(dpr, 2)` agar hemat GPU & tetap tajam.
  - Frame cap lembut ~30 FPS (atau delta-time clamped `<= 0.05s`) untuk mengurangi konsumsi baterai.
  - Jumlah partikel terukur per kepadatan (`low`, `medium`, `high`) — misalnya `sakura` 10 / 20 / 32, `rain` 28 / 55 / 85, `snow` 16 / 32 / 52, `fireflies` 8 / 16 / 26, `bokeh` 6 / 12 / 18.
- `stage.js`:
  - Pada `StageAPI.pause()` / `resume()` dan `visibilitychange`, ikut panggil `window.ParticleEngine?.pause?.()` / `resume?.()`.
  - Ekspos `window.StageAPI.setParticle = function (effect, density) { window.ParticleEngine?.setConfig?.(effect, density); }`.
- `Live2DStageController.kt`:
  - Tambah `fun setParticle(effect: String, density: String) {}` di interface `Live2DStageController`.
  - Simpan `pendingParticleEffect` & `pendingParticleDensity` di `WebViewLive2DStageController`, terapkan di `onPageFinished` dan pada `setParticle(...)`.

### B. Model & Resolver (`live2d/StageParticleModels.kt` & `StageScheduleModels.kt` / `StageScheduleResolver.kt`)
- Enum `StageParticleEffect(val id: String, val label: String)`:
  `NONE("none", "Mati")`, `SAKURA("sakura", "Sakura")`, `LEAVES("leaves", "Daun Hijau")`, `AUTUMN("autumn", "Daun Gugur")`, `RAIN("rain", "Hujan")`, `SNOW("snow", "Salju")`, `BUBBLES("bubbles", "Gelembung")`, `FIREFLIES("fireflies", "Kunang-kunang")`, `EMBERS("embers", "Bara Hangat")`, `SPARKLES("sparkles", "Bintang Rem")`, `BOKEH("bokeh", "Bokeh")`.
- Enum `StageParticleDensity(val id: String, val label: String)`:
  `LOW("low", "Tipis")`, `MEDIUM("medium", "Sedang")`, `HIGH("high", "Lebat")`.
- Tambah pref keys di `StageSchedulePrefsKeys`:
  - `PREF_PARTICLE_MANUAL = "asisten_stage_particle_effect"` (default `"none"`)
  - `PREF_PARTICLE_DENSITY = "asisten_stage_particle_density"` (default `"medium"`)
  - `PREF_PARTICLE_LAST_KEY = "asisten_stage_schedule_particle_last_key"`
- Perluas `StageScheduleSlotConfig` dengan `val particleEffect: String? = null` (backward compatible dengan JSON lama tanpa field ini karena default `null`).
- Perluas `StageScheduleConfig` dengan `val particleScheduleEnabled: Boolean = false` (backward compatible dengan JSON lama).
- Tambah `StageScheduleResolver.resolveEffectiveParticleEffect(slotEffect: String?, manualEffect: String): String`.
- Default rekomendasi saat `defaultSlots()` dibuat? Agar jadwal lama/baru tidak tiba-tiba mengubah tampilan bila user tidak memilih, default `particleEffect` tiap slot = `null` (atau UI bisa menampilkan preset cepat / default saat dipilih). *Keputusan:* `defaultSlots()` mengisi `null` (ikuti manual) supaya konsisten dengan wallpaper & kostum — kecuali user memilih efek per slot.

### C. Integrasi `AsistenViewModel.kt`
- Tambah di `AsistenUiState`: `stageParticleEffect: String = "none"`, `stageParticleDensity: String = "medium"`.
- Tambah method publik:
  - `setStageParticleEffect(effectId: String)` (simpan manual, mark `PREF_PARTICLE_LAST_KEY = occurrence.cycleKey` bila `particleScheduleEnabled`, langsung apply ke stage).
  - `setStageParticleDensity(densityId: String)` (simpan global, langsung apply ke stage).
  - `setParticleScheduleEnabled(enabled: Boolean)` (clear override & evaluate saat ON; kembali ke manual saat OFF).
  - `setStageScheduleSlotParticle(slotId: String, effectId: String?)` (clear override & re-evaluate hanya jika `targetSlot` sedang aktif).
- Ikut dievaluasi di `refreshAsistenPrefsIntoState()`, `evaluateStageSchedule()`, `setStageScheduleSlotTime()` (jika `activeSlotChanged`), dan `syncStageScheduleTicker()` (`wallpaperScheduleEnabled || costumeScheduleEnabled || particleScheduleEnabled`).
- Pergantian partikel ringan sehingga **tidak** perlu ditunda saat Rem bicara atau Mode Telepon.

### D. UI Setelan (`ui/setelan/SetelanStageScheduleSection.kt` & `SetelanScreen.kt` & `MainActivity.kt`)
- Di dalam kartu **Tampilan** (sekitar `StageScheduleSection`):
  - Bagian **Efek Partikel (Manual)**: pemilih efek (dialog grid/list kompak) + 3 chip segmen kepadatan (`Tipis` / `Sedang` / `Lebat`).
  - Di **Jadwal Otomatis Panggung**: tambah switch ke-3 **`Ganti Partikel Otomatis`**.
  - Di tiap baris 4 slot (`Pagi`, `Siang`, `Sore`, `Malam`): bila `particleScheduleEnabled` ON, tampilkan pemilih partikel (`Default` + 11 pilihan efek).
  - Pastikan layout slot tetap lega pada layar sempit (taruh pemilih kostum/partikel di baris kedua ringkas di dalam kartu slot bila lebih dari 1 toggle ON).

### E. Yang Diserahkan ke Implementer
- Detail parameter gerak/kecepatan/rotasi/sway tiap efek di `particles.js`.
- Layout dialog pemilih efek partikel & penanganan responsif baris slot saat 2 atau 3 toggle jadwal ON bersamaan.
- Pembaruan `README.md` (termasuk struktur aset `assets/live2d/particles/` dan fitur partikel).
