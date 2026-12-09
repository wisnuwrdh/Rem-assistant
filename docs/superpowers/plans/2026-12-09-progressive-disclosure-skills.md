# Progressive Disclosure Skill System Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Switch Rem Assistant's chat skill pipeline to Hybrid Progressive Disclosure with LLM-driven `load_skill`, slim Layer 1 catalog, dynamic `manage_skill` scoping, noise-free reference retrieval, 2-turn smart sticky decay, and a manual `+ Skill` chat picker.

**Architecture:** `RemPromptBuilder` emits a slim Layer 1 skill catalog (`id`, `title`, `description`) and pre-loads only UI-guided, manually pinned, or explicitly named/active-sticky skills. `RemToolDefinitions` adds `load_skill` (mapped via `ToolCallMapper` to the `skills` search path in `LocalArchiveSearchEngine`) and mounts `manage_skill` only when skill-creation context is active. `RemChatOrchestrator` manages 2-turn sticky decay in `SharedPreferences` without any Room migration, while `AsistenScreen` exposes a `+ Skill` pin/unpin picker in the chat header bar.

**Tech Stack:** Kotlin, Jetpack Compose, Room (no schema changes), SharedPreferences, JUnit4.

**Spec:** `docs/superpowers/specs/2026-12-09-progressive-disclosure-skills-design.md`

---

### Task 1: Progressive Disclosure Selection & Sticky Decay Helpers (`RemSkillRegistry.kt`)
- [ ] Add unit tests in `RemSkillRegistryTest.kt` for `selectSkillsProgressive` (ignores general-chat keywords, pre-loads pinned/explicit `"pakai skill <id/title>"`/UI sessions, releases on opt-out) and `shouldDecayAutoSkills` (domain shift & 2-turn idle decay).
- [ ] Implement `selectSkillsProgressive(...)`, `matchesExplicitSkillInvocation(...)`, and `shouldDecayStickySkills(...)` on `RemSkillSelector`, plus `resolveSkillsForTurn(..., progressiveMode: Boolean = true, pinnedSkillIds: Set<String> = emptySet())` on `RemSkillRegistry`.

### Task 2: Noise-Free Reference Retrieval (`SkillReferenceRetriever.kt`)
- [ ] Check & update `SkillReferenceRetrieverTest.kt` so unrelated queries return empty chunks instead of 2 forced fallback chunks, and `targetSkillId` with blank query returns `SKILL.md` + `referenceFiles` without unsolicited chunks.
- [ ] Remove `.ifEmpty { scored.take(minOf(2, maxChunks)) }` in `SkillReferenceRetriever.rankChunks` and skip chunk loading when `targetSkillId != null && qTrim.isBlank()` in `searchSkillsAndReferences`.

### Task 3: `load_skill` Tool & Dynamic `manage_skill` Scoping (`ToolCallingModels.kt`, `ToolCallMapper.kt`, `RemPromptBuilder.kt`, `RemChatOrchestrator.kt`)
- [ ] Add unit tests in `ToolCallMapperTest.kt` and `RemPromptBuilderSkillTest.kt` for `load_skill` mapping, `toolsForContext(...)`, and `assembleCompactSkillCatalogSection(...)`.
- [ ] Add `load_skill` tool and `toolsForContext(isTemporary, includeManageSkill)` in `RemToolDefinitions`; map `load_skill` in `ToolCallMapper`; add compact catalog in `RemPromptBuilder`; handle `load_skill` + conditional `manage_skill` + 2-turn sticky decay in `RemChatOrchestrator`.

### Task 4: Manual `+ Skill` Pin Picker in Chat UI (`AsistenViewModel.kt`, `AsistenScreen.kt`)
- [ ] Add `pinnedSkillIds` / `temporaryPinnedSkillIds` state and `togglePinSkillInSession(skillId)` in `AsistenViewModel` (persisted per session via `asistenPrefs`).
- [ ] Update `ActiveSessionSkillsBar` in `AsistenScreen.kt` to render a `+ Skill` chip (always accessible when `skillsEnabled`) opening a multi-skill toggle dialog to pin/unpin skills directly in chat.
