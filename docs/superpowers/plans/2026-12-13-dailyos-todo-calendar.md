# Daily OS To-Do Calendar & Top Bar Settings Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Menambahkan tampilan kalender jadwal di dalam tab `To-Do` Daily OS (mengikuti desain `CalendarCard` di tab Statistik) dan memindahkan tombol `Setting` ke Top Bar sehingga bottom nav menjadi 4 tab.

**Architecture:** Memanfaatkan field `DailyOsTodoEntity.deadline` (`YYYY-MM-DD`) yang sudah ada tanpa migrasi database Room. Ekstrak komponen grid kalender bersama (`MonthlyCalendarShell`) di `DailyOsScreen.kt` untuk dipakai oleh `CalendarCard` (Statistik) dan `TodoCalendarCard` (To-Do), serta menambah helper murni di `DailyOsHelpers` dan parameter `initialDeadline` pada `TodoEditorModal`.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3, JUnit 4 (JVM unit test).

**Spec:** `docs/superpowers/specs/2026-12-13-dailyos-todo-calendar-design.md`

## Global Constraints

- Tanpa perubahan skema database Room (`AssistantDatabase` tetap v22) dan tanpa perubahan format backup JSON v3.
- Bottom bar Daily OS hanya menampilkan 4 tab: `Habit`, `To-Do`, `Statistik`, `AI`.
- Tombol Pengaturan berada di Top Bar sebelah tombol ganti tema.
- Kalender To-Do berada di dalam tab `To-Do` melalui toggle `Daftar | Kalender` dan mencontek desain `CalendarCard`.
- Seluruh perubahan modul harus disertai pembaruan `README.md`.

## Review Focus

- Tanggal invalid/kosong atau berisi spasi pada `DailyOsTodoEntity.deadline` tidak boleh melempar `DateTimeParseException` dan tidak boleh muncul pada tanggal kalender mana pun.
- Menekan tombol Back sistem saat halaman `SETTINGS` dibuka dari Top Bar harus kembali ke tab utama sebelumnya, bukan menutup seluruh overlay Daily OS.
- Saat `todos` kosong di mode `Kalender`, kartu kalender tetap tampil agar pengguna dapat memilih tanggal dan menambah tugas langsung.
- Mengklik tombol `+` (FAB) atau `"+ Jadwalkan"` saat berada di mode `Kalender` harus mengisi `deadline` awal ke `selectedTodoDate`, sedangkan membuka `+` di mode `Daftar` harus membiarkan `deadline` kosong.
- Tugas yang dijadwalkan ulang 1-tap dari bagian `"Belum Dijadwalkan"` harus mempertahankan status `done`, `priority`, dan `subtasksJson`-nya.

---

### Task 1: Tambah Enum & Helper Kalender To-Do di `DailyOsModels.kt` + Unit Test

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsModels.kt`
- Create: `android/app/src/test/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsTodoCalendarHelpersTest.kt`

**Interfaces:**
- Produces:
  - `enum class DailyOsTodoViewMode { LIST, CALENDAR }`
  - `data class DailyOsTodoDot(val priority: String, val done: Boolean)`
  - `DailyOsHelpers.todosForDate(todos: List<DailyOsTodoEntity>, dateStr: String): List<DailyOsTodoEntity>`
  - `DailyOsHelpers.unscheduledActiveTodos(todos: List<DailyOsTodoEntity>): List<DailyOsTodoEntity>`
  - `DailyOsHelpers.todoCalendarDots(todos: List<DailyOsTodoEntity>, dateStr: String, maxDots: Int = 3): List<DailyOsTodoDot>`

- [ ] **Step 1: Write failing unit tests in `DailyOsTodoCalendarHelpersTest.kt`**

Test `todosForDate` (mencocokkan `deadline.trim()`, mengurutkan pending sebelum done lalu `urgent` -> `soon` -> `normal` -> `sortOrder`, mengabaikan deadline kosong/spasi), `unscheduledActiveTodos` (hanya `!done && deadline.isBlank()` terurut prioritas), dan `todoCalendarDots` (pending diprioritaskan sebelum done, dibatasi `maxDots = 3`).

- [ ] **Step 2: Run unit test to verify failure**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.ui.apps.dailyos.DailyOsTodoCalendarHelpersTest" --no-daemon`
Expected: FAIL because symbols do not exist yet.

- [ ] **Step 3: Implement `DailyOsTodoViewMode`, `DailyOsTodoDot`, and `DailyOsHelpers` functions in `DailyOsModels.kt`**

Add `DailyOsTodoViewMode` and `DailyOsTodoDot` near `DailyOsTab`, and implement `todosForDate`, `unscheduledActiveTodos`, `todoCalendarDots` with shared `priorityRank(priority: String)` helper.

- [ ] **Step 4: Run unit tests to verify pass**

Run: `gradle :app:testDebugUnitTest --tests "com.ecosystemku.assistant.ui.apps.dailyos.*" --no-daemon`
Expected: PASS.

---

### Task 2: Tambah `initialDeadline` di `TodoEditorModal` (`DailyOsModals.kt`)

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsModals.kt:506-530`

**Interfaces:**
- Consumes: `TodoEditorModal`
- Produces: `TodoEditorModal(..., initialDeadline: String = "", ...)`

- [ ] **Step 1: Add `initialDeadline: String = ""` parameter to `TodoEditorModal`**

Initialize `deadline` state as `remember(editTodo, initialDeadline) { mutableStateOf(editTodo?.deadline ?: initialDeadline) }`.

---

### Task 3: Pindahkan Settings ke Top Bar & Tambah Mode Kalender di Tab To-Do (`DailyOsScreen.kt`)

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/apps/dailyos/DailyOsScreen.kt`

**Interfaces:**
- Consumes: `DailyOsTodoViewMode`, `DailyOsTodoDot`, `DailyOsHelpers.todosForDate`, `DailyOsHelpers.unscheduledActiveTodos`, `DailyOsHelpers.todoCalendarDots`, `TodoEditorModal(..., initialDeadline = ...)`
- Produces:
  - Top Bar Settings button (`Icons.Outlined.Settings`) + 4-tab Bottom Nav (`Habit`, `To-Do`, `Statistik`, `AI`)
  - Shared `MonthlyCalendarShell(...)` used by both `CalendarCard` (Stats) and `TodoCalendarCard` (To-Do)
  - `TodoTabContent` with `Daftar` | `Kalender` switcher, `TodoCalendarCard`, and collapsible `"Belum Dijadwalkan"` card with 1-tap scheduling onto `selectedTodoDate`.

- [ ] **Step 1: Update `DailyOsScreen` Top Bar, `BackHandler`, Bottom Nav (4 tabs), and `TodoEditorModal` `initialDeadline` state**
- [ ] **Step 2: Extract `MonthlyCalendarShell` from `CalendarCard` and keep `CalendarCard` behavior identical**
- [ ] **Step 3: Update `TodoTabContent` with `Daftar | Kalender` toggle, `TodoCalendarCard`, and `"Belum Dijadwalkan"` quick-schedule section**
- [ ] **Step 4: Sync `README.md` Daily OS section and run unit tests + debug build check**

Run: `gradle :app:testDebugUnitTest --no-daemon`
Expected: PASS.
