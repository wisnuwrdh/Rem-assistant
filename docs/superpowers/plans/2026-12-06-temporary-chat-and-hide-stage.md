# Temporary Chat & Hide/Show Live2D Stage Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Menambahkan dua fitur pada tab Asisten: (1) **Mode Chat Aja (Hide/Show Panggung Live2D Rem)** yang menghentikan rendering WebGL & suara chat biasa saat tersembunyi namun tetap menjaga **Mode Telepon** berfungsi dan bersuara normal, serta (2) **Chat Temporary** berbasis RAM yang ketat *read-only* tanpa menyentuh database obrolan, memori personal, Otak Digital, atau modul aplikasi mana pun.

**Architecture:** `TtsAudioManager` dan `AsistenViewModel` memisahkan `isStageHidden` (preferensi persisten + supresi audio chat biasa tanpa memblokir Mode Call) dari `isMuted` milik pengguna. Untuk Chat Temporary, `AsistenViewModel` menyimpan pesan sementara di `StateFlow` in-memory terpisah sementara `RemPromptBuilder`, `RemToolDefinitions`, dan `RemChatOrchestrator` memblokir semua tool tulis, tag mutasi, auto-learn memori/KG, dan persistensi sesi saat `isTemporary == true`.

**Tech Stack:** Kotlin, Jetpack Compose, StateFlow, OkHttp/SSE, Media3 ExoPlayer, Android WebView Live2D bridge, JUnit4.

**Spec:** [`docs/superpowers/specs/2026-12-06-temporary-chat-and-hide-stage-design.md`](../specs/2026-12-06-temporary-chat-and-hide-stage-design.md)

## Global Constraints

- Database Room `AssistantDatabase` tetap `version = 20` (tanpa migrasi SQLite baru).
- Saat `isStageHidden == true`: `AndroidView` WebView Live2D tidak di-unmount (hanya diciutkan ke tinggi `0.dp` + `stageController.setActive(false)`), suara chat biasa (`!isCallModeActive`) disenyapkan tanpa mengubah preferensi `asisten_muted`, dan **Mode Telepon tetap aktif + TTS bersuara normal**.
- Saat `isTemporaryChat == true`: ketat **Read-Only** — tidak menulis ke `chat_sessions`/`chat_messages`, tidak menjalankan `actionDispatcher.dispatch` untuk aksi tulis, tidak memanggil `extractAndPersistMemories` atau `compactSessionIfNeeded`, hanya mengirim `READ_ONLY_TOOLS` ke model, dan menghapus lampiran gambar temporary saat sesi ditutup/dibersihkan.
- Setiap perubahan wajib menjaga komentar/docstring yang tidak terkait tetap utuh dan menyinkronkan `android/README.md` di akhir.

## Review Focus

- Menyeret drag bar ke atas melewati ambang hide (`< 0.22f`) harus memicu `setStageHidden(true)` tanpa menyimpan `stageFraction` di bawah `0.35f`, agar ketika tombol Show ditekan lagi tinggi panggung kembali proporsional.
- Mengaktifkan `isStageHidden` lalu masuk ke Mode Telepon (`startCallMode`) dan keluar lagi (`exitCallMode`) tidak boleh membisukan TTS Mode Telepon maupun menghidupkan suara chat biasa secara salah.
- Mengirim pesan yang memaksa tag aksi tulis (seperti `[CUCI:ADD|...]` atau `[MEMORY:SET|...]`) di dalam Chat Temporary harus tertahan di `RemChatOrchestrator` dan tidak mengubah `CuciMoneyDao`/`UserMemoryDao`/`KronikDao`.
- Menggunakan lampiran gambar di Chat Temporary lalu menekan tombol tutup `Temporary ✕` atau pindah sesi di *Log Obrolan* harus menghapus file gambar dari `filesDir/chat_attachments/`.
- Menekan tombol hapus pesan, pilih quick-reply `[CHOICES:...]`, atau regenerate respons di Chat Temporary harus bekerja di list `temporaryMessages` (id negatif) tanpa crash pada query `chatDao` (`sid <= 0L`).

---

### Task 1: Supresi Audio Chat Tanpa Memengaruhi Mode Call & `READ_ONLY_TOOLS`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/audio/TtsAudioManager.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/audio/TtsAudioHelpersTest.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/network/ToolCallMapperSkillTest.kt` (or new assertion in existing tool test)

**Interfaces:**
- Produces in `TtsAudioManager`:
  - `fun setChatAudioSuppressed(suppressed: Boolean)`
  - `companion object.shouldSuppressChatAudio(isMuted: Boolean, isChatSuppressed: Boolean, inCall: Boolean): Boolean`
- Produces in `RemToolDefinitions`:
  - `val READ_ONLY_TOOLS: List<LlmToolDefinitionDto>`

- [ ] **Step 1: Write failing unit tests for chat-only audio suppression and read-only tool filter**

Di `TtsAudioHelpersTest.kt`, tambahkan test:
```kotlin
@Test
fun hiddenStageSuppressesNormalChatAudioButAllowsCallModeTts() {
    assertTrue(TtsAudioManager.shouldSuppressChatAudio(isMuted = false, isChatSuppressed = true, inCall = false))
    assertFalse(TtsAudioManager.shouldSuppressChatAudio(isMuted = false, isChatSuppressed = true, inCall = true))
    assertTrue(TtsAudioManager.shouldSuppressChatAudio(isMuted = true, isChatSuppressed = false, inCall = false))
    assertTrue(TtsAudioManager.shouldSuppressChatAudio(isMuted = true, isChatSuppressed = true, inCall = true))
}
```
Dan di test network (mis. `ChatSseClientTest.kt` atau `ToolCallMapperSkillTest.kt`), tambahkan test:
```kotlin
@Test
fun readOnlyToolsContainOnlySearchArchiveAndReadUrl() {
    val names = RemToolDefinitions.READ_ONLY_TOOLS.map { it.function.name }
    assertEquals(listOf("search_archive", "read_url"), names)
}
```

- [ ] **Step 2: Run unit tests locally / in CI (or check references if on-device without JVM)**

Pastikan simbol `shouldSuppressChatAudio` dan `READ_ONLY_TOOLS` belum ada sebelumnya.

- [ ] **Step 3: Implement `setChatAudioSuppressed` + `shouldSuppressChatAudio` in `TtsAudioManager.kt` and `READ_ONLY_TOOLS` in `ToolCallingModels.kt`**

Di `TtsAudioManager.kt`:
- Tambah `@Volatile private var isChatAudioSuppressed: Boolean = false`.
- Tambah `fun setChatAudioSuppressed(suppressed: Boolean)` yang mengatur flag, dan jika `suppressed && !isCallModeActive` langsung memanggil `stopTtsImmediateInternal()` dan `stopClip()`.
- Tambah helper `private fun isEffectiveTtsMuted(inCall: Boolean = isCallModeActive): Boolean = shouldSuppressChatAudio(isTtsMuted, isChatAudioSuppressed, inCall)` serta `private fun isEffectiveClipMuted(): Boolean = isClipMuted || (!isCallModeActive && isChatAudioSuppressed)`.
- Ganti pengecekan `isTtsMuted` di `startSpeechStream`, `enqueueSpeechSentence`, `finishSpeechStream`, `playTts`, dan `isClipMuted` di `playBundledAssetClip` menggunakan helper tersebut (catatan: `playTestSample` dari menu Setelan tetap diizinkan walau stage di-hide).
- Tambah `internal fun shouldSuppressChatAudio(isMuted: Boolean, isChatSuppressed: Boolean, inCall: Boolean): Boolean = isMuted || (isChatSuppressed && !inCall)` di `companion object`.

Di `ToolCallingModels.kt`:
- Tambah `val READ_ONLY_TOOLS: List<LlmToolDefinitionDto> = ALL_TOOLS.filter { it.function.name == "search_archive" || it.function.name == "read_url" }`.

- [ ] **Step 4: Re-verify `git diff --check` and symbol calls**

Run: `git diff --check android/` -> Expected: exit code 0.

---

### Task 2: Mode Read-Only Temporary di `RemPromptBuilder` & `RemChatOrchestrator`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilderSkillTest.kt`

**Interfaces:**
- Consumes: `TtsAudioManager.shouldSuppressChatAudio`, `RemToolDefinitions.READ_ONLY_TOOLS`
- Produces:
  - `PromptBuildRequest(..., val isTemporaryReadOnly: Boolean = false)`
  - `OrchestratorSnapshot(..., val isStageHidden: Boolean = false, val isTemporaryChat: Boolean = false)`
  - `OrchestratorUiCallbacks.onTemporaryReplyReady(message: ChatMessageEntity) {}`
  - `RemChatOrchestrator.streamReply(..., isTemporaryChat: Boolean = false)`
  - `RemPromptBuilder.companion.READ_ONLY_TEMPORARY_ADDENDUM: String`

- [ ] **Step 1: Write failing test for `isTemporaryReadOnly` prompt addendum in `RemPromptBuilderSkillTest.kt`**

Tambahkan unit test yang memeriksa bahwa ketika `isTemporaryReadOnly == true`, addendum read-only menyertakan aturan pelarangan mutasi data dan tetap ringkas. (Uji lewat helper murni `RemPromptBuilder.temporaryReadOnlyAddendum(isTemporary: Boolean)`).

- [ ] **Step 2: Implement `isTemporaryReadOnly` in `RemPromptBuilder.kt`**

Di `RemPromptBuilder.kt`:
- Tambah `val isTemporaryReadOnly: Boolean = false` pada `PromptBuildRequest`.
- Tambah `fun temporaryReadOnlyAddendum(isTemporary: Boolean): String` pada `companion object` yang menghasilkan `READ_ONLY_TEMPORARY_ADDENDUM` saat `true` dan `""` saat `false`, dan append setelah `CALL_MODE_ADDENDUM` di `buildPersonalizedPromptWithMeta`.
- Saat `req.isTemporaryReadOnly == true`, pastikan juga `req.kgMicroQuestionsEnabled` tidak mendorong penggalian profil ke memori.

- [ ] **Step 3: Implement temporary & hidden-stage isolation in `RemChatOrchestrator.kt`**

Di `RemChatOrchestrator.kt`:
- Tambah `val isStageHidden: Boolean = false` dan `val isTemporaryChat: Boolean = false` di `OrchestratorSnapshot`, serta `fun onTemporaryAssistantMessage(message: ChatMessageEntity)` default `{}` pada `OrchestratorUiCallbacks`.
- Tambah parameter `isTemporaryChat: Boolean = false` di `streamReply(...)`.
- Hitung `val isVoiceSuppressed = snap0.isMuted || (snap0.isStageHidden && !isCallMode)` menggantikan `!snap0.isMuted` pada `streamSpeech`, `playTts`, dan `selectChatVoiceClip`.
- Pada `promptBuilder.buildPersonalizedPromptWithMeta(...)`: teruskan `isTemporaryReadOnly = isTemporaryChat`.
- Saat `isTemporaryChat == true`:
  - Di `step == 0` dan saat `on-demand skill`: **JANGAN** memanggil `chatDao.updateActiveSkills(...)` (simpan `sessionSkillIds` hanya lokal di memori putaran ini).
  - Pilih `activeTools` dari `RemToolDefinitions.READ_ONLY_TOOLS` (bukan `ALL_TOOLS`).
  - Blokir round tool mutasi (`nonSearchToolCalls`): jika ada pada `isTemporaryChat`, paksa putaran koreksi ringan atau bersihkan niat mutasi tanpa memanggil `actionDispatcher.dispatch(...)`.
  - Di akhir loop: **JANGAN** memanggil `actionDispatcher.dispatch(...)` jika `isTemporaryChat`; jika `hadWriteIntent` dan `replyText.isBlank()`, balas `"Maaf Tuan, obrolan ini sedang dalam Mode Temporary (Read-Only), jadi Rem tidak bisa mencatat atau mengubah data. Keluar ke obrolan biasa dulu jika ingin menyimpannya ya."`.
  - Simpan pesan balasan: jika `isTemporaryChat`, panggil `callbacks.onTemporaryAssistantMessage(assistantEntity)` dan **JANGAN** memanggil `chatDao.insert` atau `chatDao.touchSession`.
  - Di pasca-balasan: **JANGAN** memanggil `extractAndPersistMemories(...)` dan `compactSessionIfNeeded(...)` saat `isTemporaryChat == true`.

- [ ] **Step 4: Verify diff cleanliness**

Run: `git diff --check android/` -> Expected: exit code 0.

---

### Task 3: State, Siklus Hidup, & Logika Temporary/Hide-Stage di `AsistenViewModel`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/ui/asisten/AsistenUiHelpersTest.kt` (new pure helper unit tests jika dibutuhkan untuk logika clamp/temporary message list)

**Interfaces:**
- Consumes: `TtsAudioManager.setChatAudioSuppressed`, `RemChatOrchestrator.streamReply(..., isTemporaryChat)`
- Produces in `AsistenUiState`:
  - `val isStageHidden: Boolean = false`
  - `val isTemporaryChat: Boolean = false`
- Produces in `AsistenViewModel`:
  - `fun toggleStageHidden()`
  - `fun setStageHidden(hidden: Boolean)`
  - `fun startTemporaryChatSession()`
  - `fun exitTemporaryChatSession()`

- [ ] **Step 1: Update `AsistenUiState` and preference persistence in `AsistenViewModel.kt`**

- Tambah `val isStageHidden: Boolean = false` dan `val isTemporaryChat: Boolean = false` pada `AsistenUiState`.
- Di `refreshAsistenPrefsIntoState()`: baca `val stageHidden = asistenPrefs.getBoolean("asisten_stage_hidden", false)`, update `_uiState`, sinkronkan `audioManager.setChatAudioSuppressed(stageHidden)` dan `syncStageActive()`.
- Tambah helper `private fun syncStageActive()`:
  `stageController.setActive(isForeground && isAsistenTabActive && !_uiState.value.isCallModeActive && !_uiState.value.isStageHidden)` dan panggil dari `setForegroundActive`, `setAsistenTabActive`, `startCallMode`, `exitCallMode`, dan `setStageHidden`.

- [ ] **Step 2: Implement `setStageHidden(hidden: Boolean)` and `toggleStageHidden()` + drag-to-hide threshold**

- `setStageHidden(hidden: Boolean)`:
  - Simpan `"asisten_stage_hidden"` ke `asistenPrefs`.
  - Update `_uiState` dengan `isStageHidden = hidden` (pastikan `isChatOpen = true` bila `hidden == true`).
  - Panggil `audioManager.setChatAudioSuppressed(hidden)` dan `syncStageActive()`.
  - Jika `hidden`: hentikan `idleTimerJob` + `hideIdleBubble()`. Jika `!hidden`: panggil `resetIdleTimer()`, serta `retryModel()` jika `modelError == "renderer_gone"`.
- Di `onStageDragDelta(deltaFraction: Float)`:
  - Jika `!_uiState.value.isChatOpen || _uiState.value.isStageHidden` return.
  - Hitung `rawNext = _uiState.value.stageFraction + deltaFraction`. Jika `rawNext < 0.22f`, langsung panggil `setStageHidden(true)` tanpa menyimpan angka < `0.35f` ke `asisten_stage_fraction`. Selain itu jalankan `coerceIn(0.35f, 0.70f)` seperti biasa.

- [ ] **Step 3: Implement In-Memory Temporary Session (`startTemporaryChatSession` / `exitTemporaryChatSession`) & operations**

- Tambah `private val _temporaryMessages = MutableStateFlow<List<ChatMessageEntity>>(emptyList())`, `private val nextTempMsgId = AtomicLong(-1L)`, dan `private var lastRegularSessionId: Long = 0L`.
- Ubah kolektor pesan di `startObservers()` dengan `combine(_activeSessionId.flatMapLatest { ... }, _temporaryMessages, _uiState.map { it.isTemporaryChat }.distinctUntilChanged())`: jika `isTemporaryChat` gunakan `_temporaryMessages`, jika tidak gunakan hasil query `chatDao.observeRecentBySession`.
- `startTemporaryChatSession()`:
  - Jika `_uiState.value.isThinking` return; hentikan `audioManager.stop()`.
  - Catat `lastRegularSessionId` dari `_activeSessionId.value` (jika `> 0L`).
  - Bersihkan lampiran temporary lama (jika sebelumnya sudah di temporary), isi `_temporaryMessages` dengan 1 pesan salam read-only ber-ID `-1L`, dan set `_uiState.update { it.copy(isTemporaryChat = true, errorMessage = null) }`.
- `exitTemporaryChatSession()`:
  - Jika `_uiState.value.isThinking`: panggil `cancelGeneration()`.
  - Hentikan `audioManager.stop()`, kumpulkan lampiran dari `_temporaryMessages.value`, kosongkan `_temporaryMessages.value`, hapus lampiran yang tidak direferensikan lewat `deleteUnreferencedAttachments(...)`, kembalikan `isTemporaryChat = false` & `currentSessionId = lastRegularSessionId.takeIf { it > 0L } ?: _activeSessionId.value`.
- Update `startNewChatSession()`, `switchChatSession()`, `deleteChatSession()` agar otomatis keluar/membersihkan temporary state bila sedang di `isTemporaryChat`.
- Update `sendMessageInternal`, `selectMessageChoices`, `deleteSingleMessage`, `regenerateAssistantMessage`, `clearChatHistoryOnly`, dan `OrchestratorUiCallbacks`:
  - Saat `isTemporaryChat == true`: semua baca/tulis pesan memakai `_temporaryMessages` + `nextTempMsgId.getAndDecrement()` (tanpa sentuh `chatDao`), `historyOverride` dibangun langsung dari `_temporaryMessages.value.takeLast(10)` lewat `chatOrchestrator.buildHistoryTurns(...)`, dan `streamAssistantReply` dipanggil dengan `sessionId = 0L, isTemporaryChat = true`.

- [ ] **Step 4: Add unit tests for pure UI/temp state helpers and check diff**

Pastikan helper pembentuk daftar pesan temporary & drag threshold teruji dan `git diff --check android/` clean.

---

### Task 4: UI Header Chat (`AsistenScreen`), Wiring (`MainActivity`), & Sinkronisasi Dokumentasi

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenScreen.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt`
- Modify: `android/README.md`

**Interfaces:**
- Consumes from `AsistenViewModel`: `uiState.isStageHidden`, `uiState.isTemporaryChat`, `toggleStageHidden`, `startTemporaryChatSession`, `exitTemporaryChatSession`.

- [ ] **Step 1: Update `AsistenScreen.kt` stage layout & header controls**

- Tambah callback opsional pada `AsistenScreen`:
  - `onToggleStageHidden: () -> Unit = {}`
  - `onStartTemporaryChat: () -> Unit = {}`
  - `onExitTemporaryChat: () -> Unit = {}`
- Ubah tata letak `Column` utama di `AsistenScreen`:
  - Ketika `uiState.isStageHidden == true`: ciutkan `Box` panggung Live2D ke `.fillMaxWidth().height(0.dp)` (dengan `AndroidView` tetap ada di pohon komposisi supaya tidak recreate WebView) dan beri sheet chat `.weight(1f)`.
  - Ketika `uiState.isStageHidden == false`: pertahankan animasi `stageWeight` (`coerceIn(0.35f, 1f)`).
- Di header atas sheet chat:
  - Jika `uiState.isTemporaryChat`: tampilkan chip **`Temporary ✕`** di kiri menggantikan selector judul sesi, dan tampilkan bar info tipis di bawah header (*"Obrolan sementara • Ketat Read-Only, tak masuk memori/riwayat"*).
  - Tambah tombol ikon mata (`Icons.Outlined.VisibilityOff` saat panggung tampil, `Icons.Outlined.Visibility` saat panggung tersembunyi) untuk `onToggleStageHidden()`.
  - Jika `uiState.isStageHidden && !uiState.isCallModeActive`: tampilkan indikator muted pada ikon speaker (tap menampilkan banner atau toggle normal sesuai perilaku aman).
  - Di menu titik tiga (`···`): tambah item **"Chat Temporary"** (memanggil `onStartTemporaryChat()`, atau **"Keluar Mode Temporary"** jika sudah aktif) serta opsi **Sembunyikan/Tampilkan Rem**.
- Update placeholder kapsul input: jika `uiState.isTemporaryChat`, ubah placeholder menjadi `"Ketik pesan sementara (Read-Only)..."`.

- [ ] **Step 2: Wire new callbacks in `MainActivity.kt` and update `android/README.md`**

- Hubungkan `onToggleStageHidden = asistenViewModel::toggleStageHidden`, `onStartTemporaryChat = asistenViewModel::startTemporaryChatSession`, `onExitTemporaryChat = asistenViewModel::exitTemporaryChatSession` pada `AsistenScreen(...)` di `MainActivity.kt`.
- Perbarui `android/README.md` di bagian **Tab 1 — `Asisten`** untuk mendokumentasikan **Mode Chat Aja (Hide/Show Panggung Rem)** dan **Chat Temporary (Ketat Read-Only In-Memory)**.

- [ ] **Step 3: Verification**

Run:
1. `git diff --check android/` (pastikan exit code 0).
2. Di Android Studio / GitHub Actions CI: `./gradlew testDebugUnitTest :app:assembleDebug` (verifikasi seluruh unit test lulus dan APK terbuild bersih).
3. Verifikasi manual di perangkat:
   - Hide Rem lewat tombol mata & lewat drag bar mentok atas -> animasi berhenti, chat biasa senyap, ketuk tombol Call -> Call Mode & TTS tetap berfungsi -> tutup Call & Show Rem -> model langsung tampil tanpa reload WebGL.
   - Masuk Chat Temporary -> tanya sesuatu + uji suruh `"catat pengeluaran kopi 15000"` -> Rem menolak sopan read-only -> cek CuciMoney+ & Log Obrolan bersih -> keluar Temporary -> kembali ke sesi sebelumnya dan gambar temporary terhapus.

---

## Self-Review Summary

- **Spec coverage:** Seluruh keputusan spec tercakup (Task 1: supresi audio + `READ_ONLY_TOOLS`; Task 2: prompt + blokir mutasi + bypass auto-learn; Task 3: `StateFlow` RAM temporary + lifecycle `setActive` + drag-to-hide; Task 4: UI `0.dp` keep-alive + pill `Temporary ✕` + ikon mata + README).
- **Type & signature consistency:** Nama properti (`isStageHidden`, `isTemporaryChat`), helper (`shouldSuppressChatAudio`, `READ_ONLY_TOOLS`, `temporaryReadOnlyAddendum`), dan callback (`onToggleStageHidden`, `onStartTemporaryChat`, `onExitTemporaryChat`) konsisten lintas 4 task.
- **Scope check:** Tidak menyentuh skema SQLite Room v20, terpisah jelas antar komponen.
