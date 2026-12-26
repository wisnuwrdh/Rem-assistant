# Rem Stage Awareness (Level 1) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make Rem aware of her current Live2D stage state (active costume display name, particle effect & density, custom/default wallpaper status + dim percentage, and whether the stage is hidden) on every chat turn without breaking prompt caching or overlay mode.

**Architecture:** Pass lightweight nullable stage fields from `AsistenUiState` → `OrchestratorSnapshot` → `PromptBuildRequest` and render a compact `## Kondisi Panggung Saat Ini` block inside `RemPromptBuilder.loadAndBuildBaseContext`'s dynamic `timeAndImageSection` (after the static prompt prefix). Keep all new fields defaulted to `null` / `false` so callers without a stage (such as `AssistOverlayViewModel` and existing tests) remain untouched and emit no stage section.

**Tech Stack:** Kotlin, Android (Gradle JVM unit tests with JUnit 4 + `java.lang.reflect.Proxy` DAO stubs).

**Spec:** Agreed inline in conversation (Level 1 scope: awareness only — no vision description generation, no DB migration, no stage control tools, no UI changes).

## Global Constraints

- Zero DB migrations, zero new SharedPreferences keys, zero new UI screens or dialogs.
- Static prompt prefix (`BASE_SYSTEM_PROMPT`, tool addendum, `prefixPostTools`, installed skill catalog, `staticSkillSection`) must remain byte-for-byte unchanged so LLM prompt caching is preserved.
- New fields on `OrchestratorSnapshot` and `PromptBuildRequest` must have default values (`null` for stage strings, `false` for `isStageHidden`) so `AssistOverlayViewModel` and existing tests compile and behave identically without edits.
- Keep injected text concise (~25–35 input tokens per turn) and instruct Rem to mention stage details only when relevant or asked.
- Android project uses Gradle inside `android/` (`./gradlew :app:testDebugUnitTest`).

## Review Focus

- **Overlay mode (`AssistOverlayViewModel`):** All three stage string fields are `null` → `## Kondisi Panggung Saat Ini` must be completely omitted even if `isStageHidden` were toggled.
- **Hidden stage (`isStageHidden = true`):** When stage context fields are present and `isStageHidden = true`, the prompt must explicitly say `"panggung sedang disembunyikan"`.
- **Fallback costume display name:** When `remCostume` id is not found in `availableCostumes` (e.g., race condition during import/delete), `buildOrchestratorSnapshot()` must fall back to `st.remCostume` (or `null` if blank) instead of throwing or emitting an empty string.
- **Particle `NONE` & wallpaper dim bounds:** When `stageParticleEffect` is `"none"` or unrecognized, `StageParticleEffect.fromIdOrDefault` resolves to `NONE` and prints `"partikel Mati"`; `stageWallpaperDim` is coerced to `0f..0.8f` and rounded to an integer percentage (`0%..80%`).
- **Mid-session stage changes & prompt cache order:** Because `PromptTurnCache` is instantiated fresh per turn in `RemChatOrchestrator`, changing costume/particle between turns reflects immediately; and `## Kondisi Panggung Saat Ini` always appears after `BASE_SYSTEM_PROMPT`, tool addendum, skill catalog, and `## Suasana & Kedekatan`.

---

## File Structure

| Action | File | Responsibility |
|---|---|---|
| Modify | `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt` | Add optional stage fields to `PromptBuildRequest`, add `formatStageContextSection(...)` helper (companion object), and append it inside `timeAndImageSection`. |
| Modify | `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt` | Add optional stage string fields to `OrchestratorSnapshot` and forward them + `isStageHidden` into `PromptBuildRequest(...)`. |
| Modify | `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt` | Add pure helper `formatStageContextFields` (or compute inline via `companion object` / internal helper) and populate the new `OrchestratorSnapshot` fields inside `buildOrchestratorSnapshot()`. |
| Create | `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilderStageContextTest.kt` | Unit tests covering omission when `null`, full stage formatting, hidden stage, partial fields, particle `NONE`, fallback costume name, and prompt cache ordering. |

---

### Task 1: Add Stage Context Fields and Rendering to `RemPromptBuilder`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt:99-127`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt:379-406`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt:1102-1110`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilderStageContextTest.kt`

**Interfaces:**
- Produces:
  - `PromptBuildRequest` new defaulted fields:
    - `val activeCostumeName: String? = null`
    - `val activeParticleLabel: String? = null`
    - `val stageWallpaperLabel: String? = null`
    - `val isStageHidden: Boolean = false`
  - `RemPromptBuilder.Companion.formatStageContextSection(activeCostumeName: String?, activeParticleLabel: String?, stageWallpaperLabel: String?, isStageHidden: Boolean): String`

- [ ] **Step 1: Write failing unit tests in `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilderStageContextTest.kt`**

Mirror the `daoProxy<T>` helper style from `RemPromptBuilderOptimizationTest.kt` and add tests:
1. `stageContextOmittedWhenAllStageLabelsAreNullEvenIfHidden()`:
   - Build prompt with `activeCostumeName = null`, `activeParticleLabel = null`, `stageWallpaperLabel = null`, `isStageHidden = true`.
   - Assert `!prompt.contains("## Kondisi Panggung Saat Ini")`.
2. `stageContextRendersAllFieldsAndAppearsAfterStaticPrefix()`:
   - Build prompt with `activeCostumeName = "Swimsuit"`, `activeParticleLabel = "Kunang-kunang (Sedang)"`, `stageWallpaperLabel = "kustom (redup 35%)"`, `isStageHidden = false`, `useNativeTools = true`.
   - Assert prompt contains:
     - `"## Kondisi Panggung Saat Ini"`
     - `"- kostum Swimsuit, partikel Kunang-kunang (Sedang), latar kustom (redup 35%), panggung tampil."`
     - `"- Sebutkan detail panggung hanya jika relevan atau ditanya Tuan (jangan diulang tiap balasan)."`
   - Assert `prompt.indexOf("## Kondisi Panggung Saat Ini") > prompt.indexOf("## Mode Tool Calling Native Aktif")` and `> prompt.indexOf("## Konteks Waktu Saat Ini")`.
3. `stageContextMarksHiddenStageAndHandlesPartialFields()`:
   - Build prompt with `activeCostumeName = "Maid"`, `activeParticleLabel = null`, `stageWallpaperLabel = null`, `isStageHidden = true`.
   - Assert prompt contains `"- kostum Maid, panggung sedang disembunyikan."` and does not contain `"partikel "` or `"latar "`.
4. `stageContextIgnoresBlankStrings()`:
   - Call `RemPromptBuilder.formatStageContextSection("   ", "", "  ", false)`.
   - Assert result is `""`.

- [ ] **Step 2: Run the new test class to verify it fails**

Run (in `android/`):
```bash
./gradlew :app:testDebugUnitTest --tests "com.ecosystemku.assistant.domain.asisten.RemPromptBuilderStageContextTest"
```
Expected: FAIL with unresolved references (`activeCostumeName`, `activeParticleLabel`, `stageWallpaperLabel`, `isStageHidden`, `formatStageContextSection`).

- [ ] **Step 3: Implement `PromptBuildRequest` fields and `formatStageContextSection` in `RemPromptBuilder.kt`**

- Add the 4 defaulted properties at the end of `PromptBuildRequest` (keeping all existing positional/named arguments backward compatible).
- Add `fun formatStageContextSection(activeCostumeName: String?, activeParticleLabel: String?, stageWallpaperLabel: String?, isStageHidden: Boolean): String` in `RemPromptBuilder.Companion`:
  - Trim each string; treat blank strings as absent.
  - If all three strings are absent, return `""`.
  - Otherwise collect present items in exact order:
    1. `"kostum $costume"`
    2. `"partikel $particle"`
    3. `"latar $wallpaper"`
    4. `if (isStageHidden) "panggung sedang disembunyikan" else "panggung tampil"`
  - Return:
    ```kotlin
    "\n\n## Kondisi Panggung Saat Ini\n" +
        "- ${parts.joinToString(", ")}.\n" +
        "- Sebutkan detail panggung hanya jika relevan atau ditanya Tuan (jangan diulang tiap balasan)."
    ```
- Inside `loadAndBuildBaseContext`, append `formatStageContextSection(...)` inside `timeAndImageSection` right after the `if (profileName.isNotBlank())` block (before `if (imageAttachments.isNotEmpty())`).

- [ ] **Step 4: Run `RemPromptBuilder` unit tests to verify they pass**

Run (in `android/`):
```bash
./gradlew :app:testDebugUnitTest --tests "com.ecosystemku.assistant.domain.asisten.RemPromptBuilderStageContextTest" --tests "com.ecosystemku.assistant.domain.asisten.RemPromptBuilderOptimizationTest" --tests "com.ecosystemku.assistant.domain.asisten.RemPromptBuilderSkillTest"
```
Expected: PASS (all tests green).

- [ ] **Step 5: Commit Task 1**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilderStageContextTest.kt
git commit -m "feat(prompt): add optional Live2D stage context section to RemPromptBuilder"
```

---

### Task 2: Thread Stage Context Through `RemChatOrchestrator`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt:43-61`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt:368-396`

**Interfaces:**
- Consumes: `PromptBuildRequest(activeCostumeName, activeParticleLabel, stageWallpaperLabel, isStageHidden)` from Task 1.
- Produces: `OrchestratorSnapshot` new defaulted fields:
  - `val activeCostumeName: String? = null`
  - `val activeParticleLabel: String? = null`
  - `val stageWallpaperLabel: String? = null`

- [ ] **Step 1: Add optional stage fields to `OrchestratorSnapshot`**

At the end of `data class OrchestratorSnapshot` in `RemChatOrchestrator.kt`, append:
```kotlin
    val activeCostumeName: String? = null,
    val activeParticleLabel: String? = null,
    val stageWallpaperLabel: String? = null
```
(`isStageHidden: Boolean = false` already exists on line 56 — reuse it.)

- [ ] **Step 2: Forward stage fields into `PromptBuildRequest(...)`**

Inside the `PromptBuildRequest(...)` constructor call around line 368 in `RemChatOrchestrator.kt`, pass:
```kotlin
    activeCostumeName = snap.activeCostumeName,
    activeParticleLabel = snap.activeParticleLabel,
    stageWallpaperLabel = snap.stageWallpaperLabel,
    isStageHidden = snap.isStageHidden
```

- [ ] **Step 3: Run orchestrator & target-resolution unit tests to verify compilation and no regressions**

Run (in `android/`):
```bash
./gradlew :app:testDebugUnitTest --tests "com.ecosystemku.assistant.domain.asisten.RemActionTargetResolutionTest" --tests "com.ecosystemku.assistant.domain.asisten.RemOrchestratorStatusTest"
```
Expected: PASS (confirms `AssistOverlayViewModel` and existing `OrchestratorSnapshot(...)` call sites still compile with defaults).

- [ ] **Step 4: Commit Task 2**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt
git commit -m "feat(orchestrator): forward stage context fields to PromptBuildRequest"
```

---

### Task 3: Populate Stage Context in `AsistenViewModel.buildOrchestratorSnapshot()`

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt:975-996`
- Modify: `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilderStageContextTest.kt` (add tests for the pure formatter helper)

**Interfaces:**
- Consumes:
  - `OrchestratorSnapshot(activeCostumeName, activeParticleLabel, stageWallpaperLabel)` from Task 2.
  - `StageParticleEffect.fromIdOrDefault(id: String?)` & `StageParticleDensity.fromIdOrDefault(id: String?)`.
  - `AsistenUiState.{remCostume, availableCostumes, stageParticleEffect, stageParticleDensity, stageWallpaperFile, stageWallpaperDim}`.
- Produces:
  - Internal pure helper `internal object StagePromptContextFormatter` (placed in `domain/asisten` or as `internal` helper functions in `AsistenViewModel.kt` — prefer `internal fun` inside `AsistenViewModel.Companion` or a small helper right next to `buildOrchestratorSnapshot` so unit tests can invoke it directly without creating an Android `Application`):
    - `fun resolveCostumeName(costumeId: String, availableCostumes: List<CostumeOption>): String?`
    - `fun resolveParticleLabel(effectId: String?, densityId: String?): String`
    - `fun resolveWallpaperLabel(wallpaperFile: String?, wallpaperDim: Float): String`

- [ ] **Step 1: Add failing unit tests for stage field formatting in `RemPromptBuilderStageContextTest.kt`**

Add test cases verifying:
1. `resolveCostumeName` returns matching `CostumeOption.displayName` (`"Swimsuit"` for `"swimsuit"`), falls back to trimmed `costumeId` when not found in `availableCostumes`, and returns `null` when `costumeId` is blank.
2. `resolveParticleLabel` returns `"Mati"` for `"none"` or unrecognized id, and `"Kunang-kunang (Lebat)"` for `("fireflies", "high")`.
3. `resolveWallpaperLabel` returns `"bawaan"` when `wallpaperFile` is `null` or blank, `"kustom (redup 35%)"` for `("wp_1.jpg", 0.35f)`, and clamps out-of-range dim values (`-0.2f` → `0%`, `1.5f` → `80%`).

- [ ] **Step 2: Run the test class to verify it fails**

Run (in `android/`):
```bash
./gradlew :app:testDebugUnitTest --tests "com.ecosystemku.assistant.domain.asisten.RemPromptBuilderStageContextTest"
```
Expected: FAIL with unresolved references for the formatter helpers.

- [ ] **Step 3: Add formatting helpers and wire them into `AsistenViewModel.buildOrchestratorSnapshot()`**

- Implement the 3 pure formatting helpers (in `RemPromptBuilder.Companion` or an `internal object` in `AsistenViewModel.kt` — keeping them right in `AsistenViewModel.kt` avoids modifying `RemPromptBuilder.kt` again, OR placing them in `RemPromptBuilder.Companion` avoids referencing `AsistenViewModel` from unit tests; check imports cleanly: `CostumeOption`, `StageParticleEffect`, and `StageParticleDensity` are pure Kotlin types with zero Android dependencies, so `internal object StagePromptContextFormatter` inside `AsistenViewModel.kt` is clean and directly testable on JVM).
- Inside `AsistenViewModel.buildOrchestratorSnapshot()`:
  ```kotlin
  activeCostumeName = StagePromptContextFormatter.resolveCostumeName(st.remCostume, st.availableCostumes),
  activeParticleLabel = StagePromptContextFormatter.resolveParticleLabel(st.stageParticleEffect, st.stageParticleDensity),
  stageWallpaperLabel = StagePromptContextFormatter.resolveWallpaperLabel(st.stageWallpaperFile, st.stageWallpaperDim),
  ```

- [ ] **Step 4: Run targeted unit tests and verify full debug compilation**

Run (in `android/`):
```bash
./gradlew :app:testDebugUnitTest --tests "com.ecosystemku.assistant.domain.asisten.RemPromptBuilderStageContextTest" --tests "com.ecosystemku.assistant.domain.asisten.RemPromptBuilderOptimizationTest" --tests "com.ecosystemku.assistant.domain.asisten.RemPromptBuilderSkillTest" --tests "com.ecosystemku.assistant.domain.asisten.RemActionTargetResolutionTest" --tests "com.ecosystemku.assistant.domain.asisten.RemOrchestratorStatusTest"
```
Expected: PASS.

- [ ] **Step 5: Commit Task 3**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilderStageContextTest.kt
git commit -m "feat(asisten): populate active Live2D stage context in OrchestratorSnapshot"
```

---

## Verification Checklist (Post-Implementation)

1. Switch costume from `Maid` → `Swimsuit`, ask Rem *"lagi pakai kostum apa?"* → Rem answers `Swimsuit` instead of defaulting to `Maid`.
2. Switch particle to `Sakura` (`Lebat`), ask *"di sekitarmu lagi ada efek apa?"* → Rem mentions Sakura (Lebat).
3. Hide the stage and ask *"kamu lagi kelihatan gak?"* → Rem knows the stage is currently hidden.
4. Normal chat unrelated to appearance (e.g., *"catat kopi 20rb"*) → Rem does not awkwardly bring up costume/particles.
5. Open Digital Assistant overlay (`AssistOverlayActivity`) → chat still works cleanly with no hallucinated stage details.

## Note on Future Level 2 (Vision Description)

This plan intentionally stops at **Level 1** (`displayName` only). If Level 2 (Vision LLM snapshot description on import) is built later, it only needs to append the stored `description` string right next to `activeCostumeName` in `StagePromptContextFormatter.resolveCostumeName(...)` without restructuring Tasks 1–3.
