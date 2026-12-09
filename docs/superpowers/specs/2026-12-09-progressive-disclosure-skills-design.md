# Progressive Disclosure Skill System (Core Chat)

**Goal:** Shift Rem Assistant's skill activation in chat from Kotlin keyword/regex guessing to LLM-driven **Progressive Disclosure** (Approach 2: Hybrid), keeping fast-path pre-load only for explicit UI flows and manual skill pinning, while cutting prompt/tool bloat and reference noise.

**Size:** Medium-small focused refactor (no Room schema migration; no external SAF/YAML/URL changes).

---

## 1. Approaches Considered

1. **Pure LLM-Driven Progressive Disclosure:** Zero Kotlin heuristics anywhere; LLM always calls `load_skill`. Cleanest, but adds a roundtrip even for explicit UI buttons (*Buat Skill Baru*, *Poles Bareng Rem*) and lacks a manual chat picker.
2. **Hybrid Progressive Disclosure *(Selected)*:** LLM decides activation via `load_skill` from a slim Layer 1 catalog (`id — description`), while preserving zero-roundtrip pre-load strictly for explicit UI entry points, manual chat-pinned skills, and explicit `"pakai skill <nama>"` requests—paired with smart 2-turn decay and no low-score chunk fallback.
3. **Tightened Heuristic Selector:** Keeps Kotlin regex as primary activator. Still prone to false-positives and incompatible with natural `description`-based skills.

---

## 2. Core Design

### Goals
- **Slim Layer 1 Catalog (`RemPromptBuilder`):** Send only `[id] Title — description` (omit `triggers`, `negative_triggers`, and `ref` lists; cap around `1200` chars) so ordinary chat stays lean.
- **LLM-Driven Layer 2 Activation (`load_skill` tool):** Add a compact `load_skill(skill_id, ref_file?)` tool (also supported via `[SEARCH:skills|skill=...]` fallback for `TEXT_TAGS_ONLY`). Returning `SKILL.md` + `references/` filenames inside the `tool` message preserves prompt prefix caching.
- **Explicit-Only Kotlin Fast-Path (`RemSkillSelector`):** Disable heuristic phrase/substring guessing for general chat. Pre-load directly *only* when:
  1. Session is *Sesi Kenali Aku* (`digital-twin-interviewer`, exclusive), *Buat Skill Baru* (`rem-skill-architect`), or KontenKu handoff (`kontenku-strategist`).
  2. Skill is manually pinned in the session via chat UI.
  3. User explicitly invokes a skill by name/slug (e.g. `"pakai skill <nama/id>"`, `"aktifkan skill ..."`).
- **Smart Sticky & Decay:** Pinned/exclusive skills persist until detached. Auto-activated skills decay after **2 consecutive neutral turns** (no `load_skill` call and no explicit mention) or immediately if the user switches to a clearly different module domain or uses an opt-out phrase (`"tanpa skill"`, `"jngn pake skill"`, etc.). Pin state is stored in `SharedPreferences` per session (`pinned_skills_<sessionId>`) so no Room migration is needed.
- **Dynamic Tool Scoping (`RemChatOrchestrator`):** Include `manage_skill` in `tools` only when `rem-skill-architect` is active or the user message explicitly mentions creating/editing/saving a skill/reference.
- **Noise-Free Layer 3 Retrieval (`SkillReferenceRetriever`):** Remove the forced `.ifEmpty { scored.take(minOf(2, maxChunks)) }` fallback in `rankChunks` when query tokens yield no score `> 0.12f`.
- **Manual Chat Skill Picker (`AsistenScreen` / `AsistenViewModel`):** Add a compact `+ Skill` chip/button in the chat sheet header/skill bar to toggle-pin any enabled non-exclusive skill directly from chat.

### Non-Goals / Anti-Goals
- External SAF recursive directory scanning, multiline YAML parsing, or GitHub URL skill import (deferred).
- Room database version bump or schema migration.
- Re-introducing Kotlin substring auto-activation in general chat.
