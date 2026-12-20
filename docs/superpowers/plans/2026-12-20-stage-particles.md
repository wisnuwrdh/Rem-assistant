# Partikel Panggung Rem (Manual & Jadwal 4 Slot) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Menambahkan 10 efek partikel panggung (+ `Mati`) dan 3 tingkat kepadatan memakai sprite sheet `4×4` transparan (`particles_4x4.png`) via Canvas 2D overlay (`particles.js`), dengan kontrol manual dan opsi jadwal otomatis 4 slot di **Setelan → Tampilan**.

**Architecture:** Dua `<canvas>` 2D ringan (`#stage-particles-back` dan `#stage-particles-front`, `pointer-events: none`) ditempatkan di `stage.html` terpisah dari WebGL PixiJS di `stage.js`. `particles.js` memotong 16 sprite dari satu file `assets/live2d/particles/particles_4x4.png`, menggambar garis hujan prosedural, membatasi FPS (~30 FPS) dan DPR (`<= 2`), serta mengikuti `pause/resume`. Sisi Kotlin memperluas `StageScheduleModels` / `StageScheduleResolver` secara backward-compatible, menambah kontrol di `Live2DStageController` & `AsistenViewModel`, dan menampilkan kontrol UI di `SetelanStageScheduleSection.kt`.

**Tech Stack:** HTML/CSS/JavaScript (Canvas 2D), Kotlin, Jetpack Compose, `kotlinx.serialization`, `SharedPreferences`, JUnit 4.

**Spec:** [2026-12-20-stage-particles-design.md](file:///data/user/0/com.agy/files/Rem-assistant/docs/superpowers/specs/2026-12-20-stage-particles-design.md)

## Global Constraints

- `AssistantDatabase` tetap `version = 22`; tidak menambah dependency baru.
- Tidak mengubah logika render WebGL / motion / `destroyModelSafely` di `stage.js` — hanya menghubungkan `pause/resume` dan `StageAPI.setParticle`.
- Seluruh 16 sel `particles_4x4.png` (256×256 per sel) dipakai dari 1 aset tunggal di `android/app/src/main/assets/live2d/particles/particles_4x4.png`.
- Backward-compatible dengan JSON `StageScheduleConfig` lama (field baru `particleScheduleEnabled` & `particleEffect` punya default).
- Override manual partikel mengikuti aturan siklus yang sama dengan wallpaper/kostum (`PREF_PARTICLE_LAST_KEY`).
- Tetap ikuti sinkronisasi `README.md`.

## Review Focus

1. **JSON jadwal lama tanpa `particleScheduleEnabled` / `particleEffect`:** `StageScheduleCodec.decode` harus sukses tanpa crash dengan default `false` / `null`.
2. **ID efek atau kepadatan tidak dikenal / rusak di prefs:** `StageParticleEffect.fromIdOrDefault` dan `StageParticleDensity.fromIdOrDefault` harus fallback ke `NONE` / `MEDIUM` (bukan blank atau crash).
3. **Overlay partikel memblokir tap/pet Live2D atau menutupi background:** CSS wajib `pointer-events: none` dan z-index tepat: `#stage-bg` (0) < `#stage-bg-dim` (1) < `#stage-particles-back` (2) < `#live2d-canvas` (3) < `#stage-particles-front` (4).
4. **Hemat baterai saat stage tersembunyi / app di background:** `ParticleEngine.pause()` harus membatalkan `requestAnimationFrame` aktif; `resume()` tidak boleh menggandakan loop rAF.
5. **Tata letak Setelan saat 3 toggle jadwal ON bersamaan:** Pemilih waktu, wallpaper, kostum, dan partikel dalam satu kartu slot harus tetap rapi dan terbaca pada layar sempit (~320–360dp).

---

### Task 1: Model Partikel, Perluasan Jadwal 4 Slot, & Unit Test (TDD)

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/live2d/StageParticleModels.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/live2d/StageScheduleModels.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/live2d/StageScheduleResolver.kt`
- Create: `android/app/src/test/java/com/ecosystemku/assistant/live2d/StageParticleScheduleTest.kt`

**Interfaces:**
- Produces:
  - `enum class StageParticleEffect(val id: String, val label: String)` (`NONE`, `SAKURA`, `LEAVES`, `AUTUMN`, `RAIN`, `SNOW`, `BUBBLES`, `FIREFLIES`, `EMBERS`, `SPARKLES`, `BOKEH`) + `fromIdOrNull(id)` + `fromIdOrDefault(id)`.
  - `enum class StageParticleDensity(val id: String, val label: String)` (`LOW`, `MEDIUM`, `HIGH`) + `fromIdOrDefault(id)`.
  - Pref keys baru di `StageSchedulePrefsKeys`: `PREF_PARTICLE_MANUAL`, `PREF_PARTICLE_DENSITY`, `PREF_PARTICLE_LAST_KEY`.
  - Field baru: `StageScheduleSlotConfig.particleEffect: String? = null`, `StageScheduleConfig.particleScheduleEnabled: Boolean = false`.
  - `StageScheduleResolver.resolveEffectiveParticleEffect(slotEffect: String?, manualEffect: String): String`.

- [ ] **Step 1: Tulis failing test di `StageParticleScheduleTest.kt`**
  - `particleEnums_fallbackSafelyOnUnknownIds()`
  - `codecDecode_acceptsLegacyJsonWithoutParticleFields()`
  - `codecNormalize_clearsBlankOrUnknownParticleId()`
  - `resolveEffectiveParticleEffect_prefersValidSlotThenManualThenNone()`
  - `codecRoundTrip_preservesParticleScheduleAndSlotEffects()`
- [ ] **Step 2: Jalankan test (atau catat bila `gradle` tidak tersedia di shell)**
- [ ] **Step 3: Implementasikan `StageParticleModels.kt`, perluas `StageScheduleModels.kt` & `StageScheduleResolver.kt`**
- [ ] **Step 4: Commit Task 1**

---

### Task 2: Aset Sprite Sheet, `particles.js`, `stage.html`, `stage.js`, & `Live2DStageController`

**Files:**
- Copy asset: `/data/user/0/com.agy/files/.gemini/antigravity-app/brain/74a6c7a0-ff0b-4057-aa4a-81661524696b/.user_uploaded/media_1797732485462_7652c74e.png` → `android/app/src/main/assets/live2d/particles/particles_4x4.png`
- Create: `android/app/src/main/assets/live2d/particles.js`
- Modify: `android/app/src/main/assets/live2d/stage.html`
- Modify: `android/app/src/main/assets/live2d/stage.js`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/live2d/Live2DStageController.kt`

**Interfaces:**
- Produces:
  - `window.ParticleEngine = { setConfig(effect, density), pause(), resume(), resize() }`
  - `window.StageAPI.setParticle(effect, density)`
  - `Live2DStageController.setParticle(effect: String, density: String) {}`
  - `WebViewLive2DStageController`: `pendingParticleEffect`, `pendingParticleDensity`, apply di `onPageFinished` dan `setParticle`.

- [ ] **Step 1: Salin `particles_4x4.png` ke `android/app/src/main/assets/live2d/particles/particles_4x4.png`**
- [ ] **Step 2: Implementasikan `particles.js`** (pemotongan grid 4×4 `256×256`, 10 efek + `none`, garis hujan prosedural + tetesan air, 2 layer belakang/depan dengan `bokeh` 100% belakang, ~30 FPS cap, DPR cap `2`, anti-duplikasi rAF loop saat `resume()`).
- [ ] **Step 3: Perbarui `stage.html` (z-index `0/1/2/3/4`, `pointer-events: none`) dan `stage.js` (`StageAPI.setParticle`, teruskan `pause/resume` & `visibilitychange` ke `ParticleEngine`).**
- [ ] **Step 4: Tambah `setParticle` di `Live2DStageController.kt`.**
- [ ] **Step 5: Cek sintaks JS dengan `node --check` (jika tersedia) atau inspeksi statis, lalu commit Task 2.**

---

### Task 3: Integrasi `AsistenViewModel.kt`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`

**Interfaces:**
- Consumes: `StageParticleEffect`, `StageParticleDensity`, `StageSchedulePrefsKeys.PREF_PARTICLE_*`, `StageScheduleResolver.resolveEffectiveParticleEffect`, `stageController.setParticle`.
- Produces:
  - Field `AsistenUiState`: `stageParticleEffect: String = StageParticleEffect.NONE.id`, `stageParticleDensity: String = StageParticleDensity.MEDIUM.id`.
  - Method publik:
    - `setStageParticleEffect(effectId: String)`
    - `setStageParticleDensity(densityId: String)`
    - `setParticleScheduleEnabled(enabled: Boolean)`
    - `setStageScheduleSlotParticle(slotId: String, effectId: String?)`

- [ ] **Step 1: Tambah field di `AsistenUiState` dan tracking `displayedStageParticleEffect` / `displayedStageParticleDensity`.**
- [ ] **Step 2: Perbarui `refreshAsistenPrefsIntoState()`, `evaluateStageSchedule()`, `setStageScheduleSlotTime()`, dan `syncStageScheduleTicker()`.**
- [ ] **Step 3: Tambah 4 method publik partikel (dengan rule override siklus saat manual diubah, dan hanya clear override saat slot aktif diubah).**
- [ ] **Step 4: Commit Task 3.**

---

### Task 4: UI Setelan (`SetelanStageScheduleSection.kt`, `SetelanScreen.kt`, `MainActivity.kt`) & `README.md`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanStageScheduleSection.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`
- Modify: `README.md`

- [ ] **Step 1: Tambah section Efek Partikel (Manual) + 3 chip kepadatan + toggle ke-3 `Ganti Partikel Otomatis` + pemilih partikel per slot (layout 2 baris kompak saat banyak kontrol aktif) + dialog `ScheduleParticlePickerDialog`.**
- [ ] **Step 2: Sambungkan parameter & callback di `SetelanScreen.kt` dan `MainActivity.kt`.**
- [ ] **Step 3: Perbarui `README.md` (fitur partikel, aset `particles/`, dan struktur file).**
- [ ] **Step 4: Commit Task 4.**
