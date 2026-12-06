# Digital Assistant Overlay & System App Launcher Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Register Asisten Rem as an Android Digital Assistant (`ACTION_ASSIST` + `VoiceInteractionService` + Quick Settings Tile) with a fast translucent bottom overlay (*"Tanya Rem"*), and let Rem launch installed Android apps and system settings screens on command.

**Architecture:** Android's `VoiceInteractionSession.onShow()` and `ACTION_ASSIST` both route to a translucent `RemAssistOverlayActivity` (`taskAffinity=""`, no Live2D WebView) backed by a lightweight `AssistOverlayViewModel` that shares `AssistantDatabase` and `RemChatOrchestrator`. Installed apps are discovered without `QUERY_ALL_PACKAGES` via `<queries>` (`ACTION_MAIN`/`CATEGORY_LAUNCHER`), resolved synchronously in `RemActionDispatcher` (feeding `[CHOICES]` back on ambiguity like *WhatsApp* vs *WA Business*), and auto-dismiss the overlay upon external launch.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3, Android `VoiceInteractionService` / `TileService` / `PackageManager`, Room SQLite, OkHttp SSE, JUnit4.

**Spec:** [2026-12-06-digital-assistant-overlay-design.md](file:///data/user/0/com.agy/files/Rem-assistant/docs/superpowers/specs/2026-12-06-digital-assistant-overlay-design.md)

## Global Constraints

- `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`; standalone BYOK Android app (`com.ecosystemku.assistant`).
- Zero `WebViewLive2DStageController` instantiation inside `RemAssistOverlayActivity`.
- Zero `QUERY_ALL_PACKAGES` permission; app discovery must use `<queries>` with `ACTION_MAIN` + `CATEGORY_LAUNCHER`.
- Internal sub-app navigation (`[OPEN:kronik|linkku|cucimoney|ideku|dailyos]`) remains strictly separate from external app/system launches (`[DEVICE:OPEN_APP|...]`, `[DEVICE:OPEN_SETTINGS|...]`).
- Overlay audio speaks following user Mute preferences (`isMuted` / `isVoiceClipMuted`), independent of `isStageHidden`, while preserving silent `"Chat Aja"` mode inside `MainActivity`.
- External launches (`OpenAppPackage`, `OpenSystemSettings`, `OpenUrl`, `SetAlarm`, `SetTimer`, `AddCalendarEvent`, `ShareText`) skip post-reply TTS and auto-dismiss (`finish()`) the overlay.
- Every code/interface change requires updating `README.md`.

## Review Focus

- **Overlay called while `"Chat Aja"` (`isStageHidden = true`) is active in `MainActivity`:** `RemChatOrchestrator` must still allow overlay audio when `suppressChatAudio = false`, while keeping `MainActivity` `"Chat Aja"` silent (`suppressChatAudio = true`).
- **Ambiguous installed app names (e.g., `"WhatsApp"` vs `"WA Business"`):** `RemActionDispatcher.dispatch()` must not launch a random match or claim success; it must populate `ambiguousHints` so Rem presents `[CHOICES:single|...]`.
- **Non-existent app name (e.g., `"buka AplikasiFiktif"`):** `RemActionDispatcher` must report target-not-found (`didMutateModuleAction = false`) so Rem does not claim it opened the app and can offer `[SEARCH:device|apps]`.
- **OEM missing specific system settings screen:** `AndroidDeviceBridge.openSystemSettings()` must catch `ActivityNotFoundException` and fall back to `Settings.ACTION_SETTINGS` without crashing.
- **Overlay dismissed mid-stream or mid-TTS:** `RemAssistOverlayActivity.onStop()` / `onDestroy()` must cancel active `streamJob` and stop `TtsAudioManager` immediately so audio never leaks over other apps.

---

## File Structure

| File | Responsibility |
| --- | --- |
| `android/app/src/main/AndroidManifest.xml` | `<queries>` for launcher apps; register `RemVoiceInteractionService`, `RemVoiceInteractionSessionService`, `RemAssistOverlayActivity`, and `RemAssistTileService` |
| `android/app/src/main/res/values/themes.xml` | Add `Theme.EcosystemKu.AssistOverlay` translucent dim theme |
| `android/app/src/main/res/xml/rem_voice_interaction.xml` | `voice-interaction-service` metadata pointing to `RemVoiceInteractionSessionService` with `supportsAssist="true"` |
| `android/app/src/main/java/com/ecosystemku/assistant/device/AndroidDeviceBridge.kt` | `InstalledAppInfo`, `DeviceActionEvent.OpenAppPackage`/`OpenSystemSettings`, `resolveInstalledApp`, `matchInstalledApps`, `listLaunchableApps`, `openSystemSettings`, `isExternalLaunchEvent` |
| `android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt` | `DeviceChatAction.OpenApp` & `DeviceChatAction.OpenSettings` parsing (`[DEVICE:OPEN_APP\|...]`, `[DEVICE:OPEN_SETTINGS\|...]`) |
| `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt` | Add `"open_app"`, `"open_settings"`, and `"app_name"` to `device_action` schema |
| `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallMapper.kt` | Map `device_action` `"open_app"` and `"open_settings"` to `DeviceChatAction` |
| `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/LocalArchiveSearchEngine.kt` | Handle `apps`/`aplikasi` query in `scope == "device"` via `AndroidDeviceBridge.listLaunchableApps` |
| `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemActionDispatcher.kt` | Resolve installed apps synchronously via `resolveInstalledApp`; set `didLaunchExternalIntent` on `ActionDispatchResult` |
| `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt` | Add `suppressChatAudio` to `OrchestratorSnapshot`; skip TTS and call `onExternalLaunchDispatched()` when `didLaunchExternalIntent == true` |
| `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt` | Document `[DEVICE:OPEN_APP\|...]` and `[DEVICE:OPEN_SETTINGS\|...]` in `BASE_SYSTEM_PROMPT` |
| `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemSessionStore.kt` | Shared Room session resolution (5-hour/day rollover), `buildOrchestratorSnapshot`, and `ActionWishlistCallbacks` factory shared by `AsistenViewModel` and `AssistOverlayViewModel` |
| `android/app/src/main/java/com/ecosystemku/assistant/assist/RemVoiceInteractionService.kt` | `VoiceInteractionService` & `VoiceInteractionSessionService` + `RemVoiceInteractionSession` launching `RemAssistOverlayActivity` |
| `android/app/src/main/java/com/ecosystemku/assistant/assist/RemAssistTileService.kt` | Quick Settings `TileService` launching `RemAssistOverlayActivity` |
| `android/app/src/main/java/com/ecosystemku/assistant/ui/assist/AssistOverlayViewModel.kt` | Lightweight `AndroidViewModel` powering the overlay without WebView/WorkManager |
| `android/app/src/main/java/com/ecosystemku/assistant/ui/assist/RemAssistOverlayActivity.kt` | Translucent overlay Activity + `AssistOverlaySheet` Compose UI |
| `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt` | Handle `EXTRA_LAUNCH_ACTION` `"start_call"` and `"open_asisten"`; expose `AsistenViewModel.startCallMode` & `openAsistenFromExternal` |
| `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt` | Add "Asisten Digital Default" row in *Notifikasi & Izin -> Akses Perangkat* |
| `README.md` | Document Digital Assistant overlay, Quick Settings Tile, and `[DEVICE:OPEN_APP]`/`[DEVICE:OPEN_SETTINGS]` |

---

### Task 1: Installed App & System Settings Launcher (`AndroidDeviceBridge` + `<queries>`)

**Files:**
- Modify: `android/app/src/main/AndroidManifest.xml:16-35`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/device/AndroidDeviceBridge.kt:29-176`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/device/AndroidDeviceBridgeAppMatchTest.kt`

**Interfaces:**
- Consumes: `com.ecosystemku.assistant.domain.asisten.TargetResolution`
- Produces:
  - `data class InstalledAppInfo(val packageName: String, val label: String)`
  - `DeviceActionEvent.OpenAppPackage(val packageName: String, val appLabel: String)`
  - `DeviceActionEvent.OpenSystemSettings(val target: String)`
  - `AndroidDeviceBridge.matchInstalledApps(apps: List<InstalledAppInfo>, rawQuery: String): TargetResolution<InstalledAppInfo>`
  - `AndroidDeviceBridge.resolveInstalledApp(context: Context, appQuery: String): TargetResolution<InstalledAppInfo>`
  - `AndroidDeviceBridge.listLaunchableApps(context: Context, query: String): String`
  - `AndroidDeviceBridge.resolveSystemSettingsAction(target: String): String`
  - `AndroidDeviceBridge.openSystemSettings(context: Context, target: String): String?`
  - `AndroidDeviceBridge.isExternalLaunchEvent(event: DeviceActionEvent): Boolean`

- [ ] **Step 1: Write the failing unit tests in `AndroidDeviceBridgeAppMatchTest.kt`**

```kotlin
package com.ecosystemku.assistant.device

import android.provider.Settings
import com.ecosystemku.assistant.domain.asisten.TargetResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidDeviceBridgeAppMatchTest {
    private val sampleApps = listOf(
        InstalledAppInfo("com.whatsapp", "WhatsApp"),
        InstalledAppInfo("com.whatsapp.w4b", "WA Business"),
        InstalledAppInfo("com.google.android.youtube", "YouTube"),
        InstalledAppInfo("com.instagram.android", "Instagram")
    )

    @Test
    fun exactAndAliasMatchesResolveUnambiguously() {
        val yt = AndroidDeviceBridge.matchInstalledApps(sampleApps, "yt")
        assertTrue(yt is TargetResolution.Found)
        assertEquals("com.google.android.youtube", (yt as TargetResolution.Found).item.packageName)

        val ig = AndroidDeviceBridge.matchInstalledApps(sampleApps, "ig")
        assertTrue(ig is TargetResolution.Found)
        assertEquals("com.instagram.android", (ig as TargetResolution.Found).item.packageName)

        val exactWab = AndroidDeviceBridge.matchInstalledApps(sampleApps, "WA Business")
        assertTrue(exactWab is TargetResolution.Found)
        assertEquals("com.whatsapp.w4b", (exactWab as TargetResolution.Found).item.packageName)
    }

    @Test
    fun ambiguousWaQueryReturnsBothWhatsAppCandidates() {
        val res = AndroidDeviceBridge.matchInstalledApps(sampleApps, "wa")
        assertTrue(res is TargetResolution.Ambiguous)
        val labels = (res as TargetResolution.Ambiguous).candidates.map { it.label }
        assertTrue("WhatsApp" in labels && "WA Business" in labels)
    }

    @Test
    fun missingAppReturnsNotFound() {
        val res = AndroidDeviceBridge.matchInstalledApps(sampleApps, "AplikasiFiktif")
        assertTrue(res is TargetResolution.NotFound)
    }

    @Test
    fun systemSettingsKeywordsMapToExpectedActions() {
        assertEquals(Settings.ACTION_WIFI_SETTINGS, AndroidDeviceBridge.resolveSystemSettingsAction("wifi"))
        assertEquals(Settings.ACTION_BLUETOOTH_SETTINGS, AndroidDeviceBridge.resolveSystemSettingsAction("bluetooth"))
        assertEquals(Settings.ACTION_VOICE_INPUT_SETTINGS, AndroidDeviceBridge.resolveSystemSettingsAction("asisten"))
        assertEquals(Settings.ACTION_SETTINGS, AndroidDeviceBridge.resolveSystemSettingsAction("sesuatu_umum"))
    }

    @Test
    fun externalLaunchEventClassificationExcludesPermissionRequests() {
        assertTrue(AndroidDeviceBridge.isExternalLaunchEvent(DeviceActionEvent.OpenAppPackage("com.whatsapp", "WhatsApp")))
        assertTrue(AndroidDeviceBridge.isExternalLaunchEvent(DeviceActionEvent.OpenSystemSettings("wifi")))
        assertTrue(AndroidDeviceBridge.isExternalLaunchEvent(DeviceActionEvent.OpenUrl("https://example.com")))
        assertFalse(AndroidDeviceBridge.isExternalLaunchEvent(DeviceActionEvent.RequestPermission("perm", "lbl")))
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd android && ./gradlew :app:testDebugUnitTest --tests "com.ecosystemku.assistant.device.AndroidDeviceBridgeAppMatchTest"`
Expected: FAIL with unresolved references `InstalledAppInfo`, `matchInstalledApps`, `resolveSystemSettingsAction`, `isExternalLaunchEvent`.

- [ ] **Step 3: Add `<queries>` launcher intent in `AndroidManifest.xml`**

In `android/app/src/main/AndroidManifest.xml` inside `<queries>`, add `<intent><action android:name="android.intent.action.MAIN" /><category android:name="android.intent.category.LAUNCHER" /></intent>`.

- [ ] **Step 4: Implement app discovery, alias matching, system settings launcher, and `isExternalLaunchEvent` in `AndroidDeviceBridge.kt`**

In `AndroidDeviceBridge.kt`:
- Add `data class InstalledAppInfo(val packageName: String, val label: String)`.
- Add `DeviceActionEvent.OpenAppPackage(val packageName: String, val appLabel: String)` and `DeviceActionEvent.OpenSystemSettings(val target: String)` and wire both in `executeAction`.
- Implement `queryLaunchableApps(context: Context): List<InstalledAppInfo>` using `PackageManager.queryIntentActivities` (handling API 33+ `ResolveInfoFlags`), excluding `context.packageName`, deduplicated by `packageName` and sorted by `label`.
- Implement `matchInstalledApps(apps: List<InstalledAppInfo>, rawQuery: String): TargetResolution<InstalledAppInfo>` expanding aliases (`wa` -> `["whatsapp", "wa"]`, `yt` -> `["youtube"]`, `ig` -> `["instagram"]`, `tele` -> `["telegram"]`, `galeri` -> `["galeri", "gallery", "photos", "foto"]`, `kamera` -> `["kamera", "camera"]`, `kalkulator` -> `["kalkulator", "calculator"]`, `setelan` -> `["setelan", "pengaturan", "settings"]`, `play store` -> `["play store", "google play"]`), scoring exact label/package > prefix > word/substring; if top tier has 1 item return `Found`, if multiple candidates tie return `Ambiguous`, else `NotFound`.
- Implement `resolveInstalledApp(context, appQuery)`, `listLaunchableApps(context, query)` (up to 25 apps), `openInstalledPackage(context, packageName, appLabel)`, `resolveSystemSettingsAction(target)`, `openSystemSettings(context, target)` (with `FLAG_ACTIVITY_NEW_TASK` and `ActivityNotFoundException` fallback to `Settings.ACTION_SETTINGS`), and `isExternalLaunchEvent(event)`.

- [ ] **Step 5: Run test to verify it passes**

Run: `cd android && ./gradlew :app:testDebugUnitTest --tests "com.ecosystemku.assistant.device.AndroidDeviceBridgeAppMatchTest"`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add android/app/src/main/AndroidManifest.xml android/app/src/main/java/com/ecosystemku/assistant/device/AndroidDeviceBridge.kt android/app/src/test/java/com/ecosystemku/assistant/device/AndroidDeviceBridgeAppMatchTest.kt
git commit -m "feat(device): add installed app discovery, alias resolution, and system settings launcher"
```

---

### Task 2: Chat Protocol, Native Tools, Device Search, & Orchestrator Audio/Auto-Dismiss Signals

**Files:**
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt` (around `DeviceChatAction`, `parseDevicePayload`)
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt:206-222`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallMapper.kt:516-565`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/LocalArchiveSearchEngine.kt:401-442`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemActionDispatcher.kt:51-58,1082-1172`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt:40-77,174-176,640-795`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt:949-964`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/network/SseTagParserTest.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/data/network/ToolCallMapperTest.kt`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/RemActionTargetResolutionTest.kt`

**Interfaces:**
- Consumes: `AndroidDeviceBridge.resolveInstalledApp`, `AndroidDeviceBridge.listLaunchableApps`, `DeviceActionEvent.OpenAppPackage`, `DeviceActionEvent.OpenSystemSettings`
- Produces:
  - `SseTagParser.DeviceChatAction.OpenApp(val appQuery: String)`
  - `SseTagParser.DeviceChatAction.OpenSettings(val target: String)`
  - `ActionDispatchResult.didLaunchExternalIntent: Boolean = false`
  - `OrchestratorSnapshot.suppressChatAudio: Boolean = isStageHidden`
  - `OrchestratorUiCallbacks.onExternalLaunchDispatched() {}`

- [ ] **Step 1: Write failing tests in `SseTagParserTest.kt`, `ToolCallMapperTest.kt`, and `RemActionTargetResolutionTest.kt`**

In `SseTagParserTest.kt`, add `deviceOpenAppAndSettingsTagsAreParsed`:
- Assert `[DEVICE:OPEN_APP|WA Business]` and `[DEVICE:BUKA_APP|YouTube]` produce `DeviceChatAction.OpenApp`.
- Assert `[DEVICE:OPEN_SETTINGS|wifi]` and `[DEVICE:SETELAN|asisten]` produce `DeviceChatAction.OpenSettings`.
- Assert `[OPEN:kronik]` still maps to `openApp = "kronik"` without creating `deviceActions`.

In `ToolCallMapperTest.kt`, add `mapToolCallsMapsDeviceOpenAppAndOpenSettings`:
- Assert `device_action` `{"action":"open_app","app_name":"WA Business"}` maps to `DeviceChatAction.OpenApp("WA Business")`.
- Assert `device_action` `{"action":"open_settings","target":"wifi"}` maps to `DeviceChatAction.OpenSettings("wifi")`.

In `RemActionTargetResolutionTest.kt`, add `orchestratorSuppressChatAudioRespectsExplicitOverride`:
- Verify `OrchestratorSnapshot(isStageHidden = true)` defaults `suppressChatAudio = true`, while `OrchestratorSnapshot(isStageHidden = true, suppressChatAudio = false)` preserves `suppressChatAudio = false`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd android && ./gradlew :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.SseTagParserTest" --tests "com.ecosystemku.assistant.data.network.ToolCallMapperTest"`
Expected: FAIL with unresolved `DeviceChatAction.OpenApp` / `DeviceChatAction.OpenSettings`.

- [ ] **Step 3: Add `OpenApp` & `OpenSettings` to `SseTagParser.kt`, `ToolCallingModels.kt`, and `ToolCallMapper.kt`**

- `SseTagParser.kt`: add `DeviceChatAction.OpenApp(val appQuery: String)` and `DeviceChatAction.OpenSettings(val target: String)`; parse `OPEN_APP`, `LAUNCH_APP`, `BUKA_APP`, `APP` and `OPEN_SETTINGS`, `SETTINGS`, `SETELAN`, `BUKA_SETELAN` in `parseDevicePayload`.
- `ToolCallingModels.kt`: add `"open_app"` and `"open_settings"` to `device_action`'s `action` enum, and add `"app_name"` string property (`"Nama aplikasi terpasang untuk open_app (atau gunakan target)"`).
- `ToolCallMapper.kt`: map `"open_app"` (`app_name` fallback `target`/`title`) and `"open_settings"` (`target` fallback `title`/`app_name`) in `mapDevice`.

- [ ] **Step 4: Wire `LocalArchiveSearchEngine.kt`, `RemActionDispatcher.kt`, `RemChatOrchestrator.kt`, and `RemPromptBuilder.kt`**

- `LocalArchiveSearchEngine.kt`: in `if (scope == "device")`, detect `wantApps = q.contains("app") || q.contains("aplikasi")` and append `AndroidDeviceBridge.listLaunchableApps(appContext, rawQuery)`.
- `RemActionDispatcher.kt`:
  - Add `val didLaunchExternalIntent: Boolean = false` to `ActionDispatchResult`.
  - On `DeviceChatAction.OpenApp`: call `AndroidDeviceBridge.resolveInstalledApp(appContext, act.appQuery)` synchronously:
    - `Found`: `onDeviceEvent(DeviceActionEvent.OpenAppPackage(res.item.packageName, res.item.label))`, add `"Buka ${res.item.label}"` to `deviceLabels`, set `didLaunchExternal = true`.
    - `Ambiguous`: add `"Aplikasi \"${act.appQuery}\" cocok ke beberapa aplikasi: ${res.candidates.take(5).joinToString(", ") { it.label }}"` to `ambiguousHints`.
    - `NotFound`: add `"Aplikasi \"${act.appQuery}\" tidak ditemukan"` to `notFoundHints` (or ensure `didMutateModuleAction = false` and surface clear note so Rem doesn't claim opened).
  - On `DeviceChatAction.OpenSettings`: `onDeviceEvent(DeviceActionEvent.OpenSystemSettings(act.target))`, set `didLaunchExternal = true`.
  - Also set `didLaunchExternal = true` for `OpenUrl`, `ShareText`, `SetAlarm`, `SetTimer`, `AddCalendarEvent` (not `SetReminder` / `CancelReminder`, which are local DB/notifications).
- `RemChatOrchestrator.kt`:
  - Add `val suppressChatAudio: Boolean = isStageHidden` to `OrchestratorSnapshot`, and `fun onExternalLaunchDispatched() {}` to `OrchestratorUiCallbacks`.
  - Change line 175 from `val isVoiceSuppressed = snap0.isMuted || (snap0.isStageHidden && !isCallMode)` to `val isVoiceSuppressed = snap0.isMuted || (snap0.suppressChatAudio && !isCallMode)`.
  - Notice `streamSpeech`: when `roundDispatch.didLaunchExternalIntent` is true, do not enqueue post-reply Cloud TTS/voice clip, and invoke `callbacks.onExternalLaunchDispatched()`.
- `RemPromptBuilder.kt`: document `[DEVICE:OPEN_APP|nama_aplikasi]` and `[DEVICE:OPEN_SETTINGS|bagian_setelan]` under `## Fungsi Perangkat Android`, and note `apps` under `scope device` in `[SEARCH:device|...]`.

- [ ] **Step 5: Run tests to verify they pass**

Run: `cd android && ./gradlew :app:testDebugUnitTest --tests "com.ecosystemku.assistant.data.network.SseTagParserTest" --tests "com.ecosystemku.assistant.data.network.ToolCallMapperTest" --tests "com.ecosystemku.assistant.domain.asisten.RemActionTargetResolutionTest"`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/data/network/SseTagParser.kt android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallingModels.kt android/app/src/main/java/com/ecosystemku/assistant/data/network/ToolCallMapper.kt android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/LocalArchiveSearchEngine.kt android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemActionDispatcher.kt android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemChatOrchestrator.kt android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemPromptBuilder.kt android/app/src/test/java/com/ecosystemku/assistant/data/network/SseTagParserTest.kt android/app/src/test/java/com/ecosystemku/assistant/data/network/ToolCallMapperTest.kt android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/RemActionTargetResolutionTest.kt
git commit -m "feat(chat): support DEVICE:OPEN_APP, DEVICE:OPEN_SETTINGS, app search, and overlay audio/dismiss hooks"
```

---

### Task 3: Shared Session/Audio Runtime & `MainActivity` Call/Asisten Deep Links

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemSessionStore.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/notifications/DailyOsNotificationHelper.kt:50-58`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt:690-776,1050-1120`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt:209-271`
- Test: `android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/RemSessionStoreTest.kt`

**Interfaces:**
- Produces:
  - `DailyOsNotificationHelper.ACTION_START_CALL = "start_call"`
  - `DailyOsNotificationHelper.ACTION_OPEN_ASISTEN = "open_asisten"`
  - `RemSessionStore.shouldRolloverSession(hasUserTurn: Boolean, lastMsgAtMs: Long, nowMs: Long, zoneId: ZoneId): Boolean`
  - `RemSessionStore.resolveOrCreateActiveSessionId(asistenPrefs: SharedPreferences, chatDao: ChatDao, profileName: String): Long`
  - `RemSessionStore.buildGreetingMessage(profileName: String): String`
  - `RemSessionStore.createWishlistCallbacks(cuciPrefs: SharedPreferences, db: AssistantDatabase): ActionWishlistCallbacks`

- [ ] **Step 1: Write failing test in `RemSessionStoreTest.kt`**

Test `shouldRolloverSession` returns `false` when `!hasUserTurn`, `false` when same day and `< 5` hours gap, `true` when gap `>= 5` hours, and `true` when calendar date changed.

- [ ] **Step 2: Run test to verify it fails**

Run: `cd android && ./gradlew :app:testDebugUnitTest --tests "com.ecosystemku.assistant.domain.asisten.RemSessionStoreTest"`
Expected: FAIL with unresolved `RemSessionStore`.

- [ ] **Step 3: Implement `RemSessionStore.kt` and extract shared session/wishlist helpers from `AsistenViewModel.kt`**

- Move/share `shouldRolloverSession`, `resolveOrCreateActiveSessionId`, `buildGreetingMessage`, and `createWishlistCallbacks` (wrapping the existing `CuciMoney` <-> `IdeKu` wishlist sync logic so both `AsistenViewModel` and `AssistOverlayViewModel` stay 100% consistent without duplicating 200 lines of DAO code).
- Pass `suppressChatAudio = st.isStageHidden` in `AsistenViewModel`'s `OrchestratorSnapshot` so `"Chat Aja"` inside `MainActivity` remains silent.

- [ ] **Step 4: Add `ACTION_START_CALL` & `ACTION_OPEN_ASISTEN` handling in `DailyOsNotificationHelper.kt` & `MainActivity.kt`**

- Add `ACTION_START_CALL` and `ACTION_OPEN_ASISTEN` constants to `DailyOsNotificationHelper`.
- In `MainActivity.kt`'s `LaunchedEffect(pendingLaunchAction)`, handle `ACTION_OPEN_ASISTEN` (close sub-app overlays, switch to `AppTab.ASISTEN`) and `ACTION_START_CALL` (close sub-app overlays, switch to `AppTab.ASISTEN`, call `asistenViewModel.startCallMode()`).

- [ ] **Step 5: Run tests to verify they pass**

Run: `cd android && ./gradlew :app:testDebugUnitTest --tests "com.ecosystemku.assistant.domain.asisten.RemSessionStoreTest"`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/domain/asisten/RemSessionStore.kt android/app/src/main/java/com/ecosystemku/assistant/notifications/DailyOsNotificationHelper.kt android/app/src/main/java/com/ecosystemku/assistant/ui/asisten/AsistenViewModel.kt android/app/src/main/java/com/ecosystemku/assistant/MainActivity.kt android/app/src/test/java/com/ecosystemku/assistant/domain/asisten/RemSessionStoreTest.kt
git commit -m "refactor(asisten): extract shared RemSessionStore and handle start_call/open_asisten launch actions"
```

---

### Task 4: System Digital Assistant Registration & Quick Settings Tile

**Files:**
- Create: `android/app/src/main/res/xml/rem_voice_interaction.xml`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/assist/RemVoiceInteractionService.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/assist/RemAssistTileService.kt`
- Modify: `android/app/src/main/res/values/themes.xml`
- Modify: `android/app/src/main/AndroidManifest.xml`

**Interfaces:**
- Produces:
  - `RemVoiceInteractionService`, `RemVoiceInteractionSessionService`, `RemVoiceInteractionSession`
  - `RemAssistTileService`
  - `Theme.EcosystemKu.AssistOverlay`
  - `RemAssistOverlayActivity` manifest declaration (`ACTION_ASSIST`, `taskAffinity=""`, `excludeFromRecents="true"`, `launchMode="singleTask"`)

- [ ] **Step 1: Add `Theme.EcosystemKu.AssistOverlay` to `themes.xml` and `res/xml/rem_voice_interaction.xml`**

- `themes.xml`: `Theme.EcosystemKu.AssistOverlay` inheriting `android:Theme.Material.NoActionBar` with `windowIsTranslucent=true`, `windowBackground=@android:color/transparent`, `backgroundDimEnabled=true`, `backgroundDimAmount=0.45f`, `statusBarColor=@android:color/transparent`, `navigationBarColor=@android:color/transparent`.
- `rem_voice_interaction.xml`: `<voice-interaction-service xmlns:android="http://schemas.android.com/apk/res/android" android:sessionService="com.ecosystemku.assistant.assist.RemVoiceInteractionSessionService" android:supportsAssist="true" />`.

- [ ] **Step 2: Create `RemVoiceInteractionService.kt` and `RemAssistTileService.kt`**

- `RemVoiceInteractionService : VoiceInteractionService` + `RemVoiceInteractionSessionService : VoiceInteractionSessionService` + `RemVoiceInteractionSession : VoiceInteractionSession`: in `onShow(args, showFlags)`, start `RemAssistOverlayActivity` (`FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_CLEAR_TOP or FLAG_ACTIVITY_SINGLE_TOP`) and call `hide()` + `finish()` so the empty system window never blocks IME/Compose.
- `RemAssistTileService : TileService`: in `onStartListening()`, set tile label `"Tanya Rem"` & `Tile.STATE_INACTIVE`; in `onClick()`, launch `RemAssistOverlayActivity` via `TileServiceCompat.startActivityAndCollapse(this, ActivityIntentWrapper)` or API 34+ `PendingIntent` overload.

- [ ] **Step 3: Register services and `RemAssistOverlayActivity` in `AndroidManifest.xml`**

Add `<service>` entries (`BIND_VOICE_INTERACTION` with `android.voice_interaction` metadata, `BIND_QUICK_SETTINGS_TILE` with `QS_TILE`) and `<activity android:name=".ui.assist.RemAssistOverlayActivity" ...>` with `android.intent.action.ASSIST`.

- [ ] **Step 4: Compile debug APK to verify manifest & resources merge cleanly**

Run: `cd android && ./gradlew :app:compileDebugKotlin`
Expected: PASS (once Task 5's `RemAssistOverlayActivity` exists, or add stub first if compiling task-by-task — better: verify Task 4 + Task 5 together, or include a minimal `RemAssistOverlayActivity` placeholder in Task 4 if running per-task compile).

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/res/xml/rem_voice_interaction.xml android/app/src/main/res/values/themes.xml android/app/src/main/java/com/ecosystemku/assistant/assist/ android/app/src/main/AndroidManifest.xml
git commit -m "feat(assist): register VoiceInteractionService, ACTION_ASSIST metadata, and Quick Settings Tile"
```

---

### Task 5: `AssistOverlayViewModel`, `RemAssistOverlayActivity`, & Setelan Shortcut

**Files:**
- Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/assist/AssistOverlayViewModel.kt`
- Create: `android/app/src/main/java/com/ecosystemku/assistant/ui/assist/RemAssistOverlayActivity.kt`
- Modify: `android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt:2455-2550`

**Interfaces:**
- Consumes: `RemSessionStore`, `RemChatOrchestrator`, `RemPromptBuilder`, `LocalArchiveSearchEngine`, `RemActionDispatcher`, `AndroidDeviceBridge`, `EcosystemKuTheme`, `RemVoiceInputDialog`
- Produces:
  - `AssistOverlayViewModel` (`uiState`, `inputText`, `streamingText`, `thinkingStatus`, `deviceEvents`, `dismissEvent`, `sendMessage`, `cancelGeneration`, `stopAudioAndStream`, `loadRecentPreview`, `selectChoices`, `startNewSession`, `addPendingImageUris`, `removePendingAttachment`)
  - `RemAssistOverlayActivity` & `AssistOverlaySheet`

- [ ] **Step 1: Implement `AssistOverlayViewModel.kt`**

- Loads prefs (`profileName`, `themeMode`, `isMuted`, `isVoiceClipMuted`, `ttsEngineMode`, `toolCallMode`, `maxTokensPreset`, `skillsEnabled`, `autoLearnMemory`, `kgMicroQuestionsEnabled`, `deviceLocationOptIn`, `memoryProfile`) and initializes `AssistantDatabase` + `RemChatOrchestrator` with `isStageHidden = true`, `suppressChatAudio = false`, `audioManager.setChatAudioSuppressed(false)`.
- Resolves active session via `RemSessionStore.resolveOrCreateActiveSessionId(...)` and observes recent messages in that session for `"Terbaru"` preview or live response display.
- When `onExternalLaunchDispatched()` fires from `RemChatOrchestrator`, emits a `dismissEvent` once `DeviceActionEvent` executes so the overlay auto-dismisses cleanly.
- `stopAudioAndStream()` stops `audioManager.stop()` and cancels `streamJob` cleanly when overlay closes (`onStop()` / `onDestroy()`).

- [ ] **Step 2: Implement `RemAssistOverlayActivity.kt` & `AssistOverlaySheet`**

- `RemAssistOverlayActivity : FragmentActivity` sets edge-to-edge transparent window, observes `AssistOverlayViewModel.deviceEvents` -> calls `AndroidDeviceBridge.executeAction(this, event)` (auto-calling `finish()` if `err == null && AndroidDeviceBridge.isExternalLaunchEvent(event)`).
- `AssistOverlaySheet` renders inside `EcosystemKuTheme(themeMode)`:
  - Fullscreen clickable scrim to dismiss (`finish()`).
  - Bottom container (`imePadding()` + `navigationBarsPadding()`, clickable-blocked so taps on sheet don't dismiss):
    - Compact **Response Card** (visible when `hasActiveOverlayTurn` or `showRecentPreview` or `errorMessage != null`): Rem circular avatar, scrollable text (`heightIn(max = 240.dp)`), `[CHOICES:...]` chips, error/status banner.
    - **Quick Action Chips** row: `"Terbaru"` (toggles/loads last 1–2 messages from active session) and `"Buka Rem"` (launches `MainActivity` with `EXTRA_LAUNCH_ACTION = ACTION_OPEN_ASISTEN` and `finish()`).
    - **Bottom Capsule (`"Tanya Rem..."`)**: `+` attachment/new-turn menu (Gallery, Camera, Obrolan Baru), `BasicTextField` (`"Tanya Rem..."`), Mic button (`RemVoiceInputDialog` / `SpeechRecognizer` with `RECORD_AUDIO` permission launcher), Call button (launches `MainActivity` with `EXTRA_LAUNCH_ACTION = ACTION_START_CALL` and `finish()`), Send/Stop button when text/attachments or `isThinking`.
- On `onStop()` / `onDestroy()`: call `viewModel.stopAudioAndStream()`.

- [ ] **Step 3: Add "Asisten Digital Default" row in `SetelanScreen.kt`**

In `SetelanScreen.kt` under `AKSES PERANGKAT` (inside `SetelanSubPage.NOTIFIKASI_IZIN`, after the Location row), add a `HorizontalDivider` and row `"Asisten Digital Default"` (`"Atur Asisten Rem agar muncul saat menekan tahan tombol Home"`) with `"Atur"` pill button calling `AndroidDeviceBridge.openSystemSettings(context, "assistant")`.

- [ ] **Step 4: Compile & run all unit tests**

Run: `cd android && ./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/com/ecosystemku/assistant/ui/assist/ android/app/src/main/java/com/ecosystemku/assistant/ui/setelan/SetelanScreen.kt
git commit -m "feat(assist): implement RemAssistOverlayActivity, AssistOverlaySheet, and Setelan assistant shortcut"
```

---

### Task 6: Documentation Sync (`README.md`)

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Update `README.md`**

- Document `[DEVICE:OPEN_APP|nama_aplikasi]` and `[DEVICE:OPEN_SETTINGS|bagian]` in the tag table (`Section 3`).
- Document `RemVoiceInteractionService`, `RemAssistOverlayActivity`, and `RemAssistTileService` (`assist/` and `ui/assist/`) in `Section 1` / `Section 4.6` / `Section 6` (`Struktur Proyek`).
- Update `AndroidDeviceBridge` description to include installed app launcher & system settings navigation.

- [ ] **Step 2: Run final unit test & debug APK build check**

Run: `cd android && ./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: PASS

- [ ] **Step 3: Commit**

```bash
git add README.md
git commit -m "docs: document Digital Assistant overlay, Quick Settings Tile, and app/system launcher"
```

---

## Self-Review

- **Spec coverage:**
  - `VoiceInteractionService` + `VoiceInteractionSessionService` + `ACTION_ASSIST` + `RemAssistTileService` + `<queries>` -> Task 1 & Task 4.
  - Translucent `RemAssistOverlayActivity` + `"Tanya Rem..."` capsule (text, mic, call, `+`, `"Terbaru"`, `"Buka Rem"`, response card, `[CHOICES]`) -> Task 5.
  - Audio enabled in overlay respecting Mute while preserving silent `"Chat Aja"` in `MainActivity`, plus auto-dismiss & TTS skip on external launches -> Task 2, Task 3, Task 5.
  - `AndroidDeviceBridge.resolveInstalledApp` + `openSystemSettings` + `[DEVICE:OPEN_APP]` / `[DEVICE:OPEN_SETTINGS]` + `[SEARCH:device|apps]` + synchronous `ambiguousHints` -> Task 1 & Task 2.
  - Setelan `"Asisten Digital Default"` shortcut -> Task 5.
  - `README.md` sync -> Task 6.
- **Type consistency check:** `DeviceActionEvent.OpenAppPackage`, `DeviceActionEvent.OpenSystemSettings`, `InstalledAppInfo`, `AndroidDeviceBridge.resolveInstalledApp`, `AndroidDeviceBridge.listLaunchableApps`, `AndroidDeviceBridge.isExternalLaunchEvent`, `ActionDispatchResult.didLaunchExternalIntent`, `OrchestratorSnapshot.suppressChatAudio`, `OrchestratorUiCallbacks.onExternalLaunchDispatched`, `RemSessionStore`, and `DailyOsNotificationHelper.ACTION_START_CALL` / `ACTION_OPEN_ASISTEN` match identically across all tasks.
- **No placeholders or undefined references:** All signatures, file paths, and assertions are concrete.
