package com.ecosystemku.assistant.ui.setelan

import android.content.Intent
import android.net.Uri
import com.ecosystemku.assistant.data.audio.AmbientMixPreset
import com.ecosystemku.assistant.data.audio.AmbientUiState
import com.ecosystemku.assistant.data.audio.CallSttMode
import com.ecosystemku.assistant.data.audio.LocalPiperModelStatus
import com.ecosystemku.assistant.data.audio.TtsEngineMode
import com.ecosystemku.assistant.data.audio.TtsProviderId
import com.ecosystemku.assistant.data.audio.TwsMicMode
import com.ecosystemku.assistant.data.backup.EcosystemZipImportResult
import com.ecosystemku.assistant.data.cloud.CloudAuthResult
import com.ecosystemku.assistant.data.cloud.CloudBackupUiState
import com.ecosystemku.assistant.data.cloud.CloudRestoreFetchResult
import com.ecosystemku.assistant.data.local.AiConfigField
import com.ecosystemku.assistant.data.local.AiConfigSnapshot
import com.ecosystemku.assistant.data.local.ConversationSummaryEntity
import com.ecosystemku.assistant.data.local.LlmProfileSlot
import com.ecosystemku.assistant.data.local.TtsFieldKind
import com.ecosystemku.assistant.data.local.UserMemoryEntity
import com.ecosystemku.assistant.data.network.MaxTokensPreset
import com.ecosystemku.assistant.data.network.MemoryProfileData
import com.ecosystemku.assistant.data.network.ToolCallMode
import com.ecosystemku.assistant.data.skills.MarkdownImportCandidate
import com.ecosystemku.assistant.data.skills.SkillReferenceFileUiItem
import com.ecosystemku.assistant.data.skills.SkillUiItem
import com.ecosystemku.assistant.live2d.CostumeOption
import com.ecosystemku.assistant.live2d.StageScheduleConfig
import com.ecosystemku.assistant.notifications.ProactiveCategory
import com.ecosystemku.assistant.ui.asisten.AsistenUiState
import com.ecosystemku.assistant.ui.asisten.AsistenViewModel

/**
 * Bundel state & callback terkelompok untuk [SetelanScreen] agar `SetelanTabHost`
 * tetap jauh di bawah batas bytecode JVM 64 KB (`MethodTooLargeException`).
 */
data class SetelanAppearanceState(
    val profileName: String,
    val themeMode: String,
    val remCostume: String,
    val availableCostumes: List<CostumeOption>,
    val isImportingCostume: Boolean,
    val describingCostumeId: String?,
    val includeCostumesInManualBackup: Boolean,
    val includeCostumesInCloudBackup: Boolean,
    val stageWallpaperFile: String?,
    val stageWallpaperDim: Float,
    val stageSchedule: StageScheduleConfig,
    val activeScheduleSlotId: String?,
    val stageParticleEffect: String,
    val stageParticleDensity: String,
    val ambientState: AmbientUiState
)

data class SetelanAppearanceActions(
    val onUpdateProfileName: (String) -> Unit,
    val onSetThemeMode: (String) -> Unit,
    val onSetRemCostume: (String) -> Unit,
    val onImportCostumeZip: (Uri) -> Unit,
    val onRenameCostume: (String, String) -> Unit,
    val onUpdateCostumeDescription: (String, String) -> Unit,
    val onAnalyzeCostume: (String) -> Unit,
    val onDeleteCostume: (String) -> Unit,
    val onSetIncludeCostumesInManualBackup: (Boolean) -> Unit,
    val onSetIncludeCostumesInCloudBackup: (Boolean) -> Unit,
    val onPickStageWallpaper: (Uri) -> Unit,
    val onChangeStageWallpaperDim: (Float) -> Unit,
    val onResetStageWallpaper: () -> Unit,
    val onToggleWallpaperSchedule: (Boolean) -> Unit,
    val onToggleCostumeSchedule: (Boolean) -> Unit,
    val onSetStageScheduleSlotTime: (String, Int, Int) -> Unit,
    val onSetStageScheduleSlotWallpaper: (String, Uri) -> Unit,
    val onClearStageScheduleSlotWallpaper: (String) -> Unit,
    val onSetStageScheduleSlotCostume: (String, String?) -> Unit,
    val onSetStageParticleEffect: (String) -> Unit,
    val onSetStageParticleDensity: (String) -> Unit,
    val onToggleParticleSchedule: (Boolean) -> Unit,
    val onSetStageScheduleSlotParticle: (String, String?) -> Unit,
    val onToggleAmbientPlaying: () -> Unit,
    val onSetAmbientChannelVolume: (String, Float) -> Unit,
    val onApplyAmbientPreset: (AmbientMixPreset) -> Unit,
    val onSaveCustomAmbientMix: (String) -> Unit,
    val onDeleteCustomAmbientMix: (String) -> Unit,
    val onSetAmbientTimerMinutes: (Int) -> Unit,
    val onResetAmbientVolumes: () -> Unit,
    val onImportCustomAmbientMusic: (Uri) -> Unit,
    val onClearCustomAmbientMusic: () -> Unit
)

data class SetelanAiVoiceState(
    val aiConfig: AiConfigSnapshot,
    val apiConnectionOk: Boolean,
    val apiConnectionLabel: String,
    val isTestingApi: Boolean,
    val toolCallMode: ToolCallMode,
    val maxTokensPreset: MaxTokensPreset,
    val customStyleInstructions: String,
    val ttsEngineMode: TtsEngineMode,
    val inspectedTtsProvider: TtsProviderId,
    val isTestingTts: Boolean,
    val ttsStatusOk: Boolean,
    val ttsStatusMessage: String?,
    val localPiperStatus: LocalPiperModelStatus,
    val isImportingLocalPiper: Boolean,
    val localPiperError: String?,
    val localPiperTestStatusOk: Boolean,
    val localPiperTestMessage: String?
)

data class SetelanAiVoiceActions(
    val onGetAiConfigValue: (AiConfigField) -> String,
    val onSaveAiConfigValue: (AiConfigField, String) -> Unit,
    val onTestApiConnection: () -> Unit,
    val onSetToolCallMode: (ToolCallMode) -> Unit,
    val onSetMaxTokensPreset: (MaxTokensPreset) -> Unit,
    val onSaveCustomStyleInstructions: (String) -> Unit,
    val onSelectLlmProfile: (LlmProfileSlot) -> Unit,
    val onSetTtsEngineMode: (TtsEngineMode) -> Unit,
    val onSelectInspectedTtsProvider: (TtsProviderId) -> Unit,
    val onGetTtsFieldValue: (TtsProviderId, TtsFieldKind) -> String,
    val onSaveTtsFieldValue: (TtsProviderId, TtsFieldKind, String) -> Unit,
    val onTestCloudTtsVoice: (TtsProviderId) -> Unit,
    val onImportLocalPiperZip: (Uri) -> Unit,
    val onDeleteLocalPiperModel: () -> Unit,
    val onTestLocalPiperVoice: () -> Unit,
    val onTestLocalPiperBilingualVoice: () -> Unit
)

data class SetelanMemorySkillsState(
    val memories: List<UserMemoryEntity>,
    val summaries: List<ConversationSummaryEntity>,
    val memoryProfile: MemoryProfileData,
    val isSynthesizingMemoryProfile: Boolean,
    val autoLearnMemory: Boolean,
    val isLearningMemory: Boolean,
    val kgNodeCount: Int,
    val kgEdgeCount: Int,
    val kgMicroQuestionsEnabled: Boolean,
    val skillsEnabled: Boolean,
    val skills: List<SkillUiItem>,
    val skillReferencesBySkillId: Map<String, List<SkillReferenceFileUiItem>>,
    val linkedSkillFolderName: String?,
    val lastSkillSyncLabel: String,
    val isSyncingSkills: Boolean,
    val kgWeeklyReflectionEnabled: Boolean,
    val kgWeeklyReflectionDay: Int,
    val kgWeeklyReflectionTime: String
)

data class SetelanMemorySkillsActions(
    val onToggleAutoLearn: (Boolean) -> Unit,
    val onToggleKgMicroQuestions: (Boolean) -> Unit,
    val onToggleSkillsEnabled: (Boolean) -> Unit,
    val onPickSkillFolder: (Uri) -> Unit,
    val onSyncSkillsNow: () -> Unit,
    val onUnlinkSkillFolder: () -> Unit,
    val onToggleSingleSkill: (String, Boolean) -> Unit,
    val onSaveManualSkill: (String?, String, String, String, List<String>, String, String) -> Unit,
    val onForkSkillToInternal: (String) -> Unit,
    val onDeleteInternalSkill: (String) -> Unit,
    val onSaveInternalReference: (String, String, String) -> Unit,
    val onDeleteInternalReference: (String, String) -> Unit,
    val onParseMarkdownCandidate: suspend (Uri) -> MarkdownImportCandidate?,
    val onImportNewSkillFromCandidate: (MarkdownImportCandidate) -> Unit,
    val onImportReferenceFromCandidate: (String, MarkdownImportCandidate) -> Unit,
    val onToggleKgWeeklyReflection: (Boolean) -> Unit,
    val onSetKgWeeklyReflectionSchedule: (Int, String) -> Unit,
    val onAddManualMemory: (category: String, label: String, value: String) -> Unit,
    val onEditMemory: (id: Long, category: String, value: String) -> Unit,
    val onSetMemoryDeprecated: (id: Long, deprecated: Boolean) -> Unit,
    val onDeleteMemory: (Long) -> Unit,
    val onDeleteSummary: (Long) -> Unit,
    val onCleanupNoisyMemories: () -> Unit,
    val onClearMemories: () -> Unit,
    val onRefreshMemoryProfile: () -> Unit,
    val onSaveMemoryProfileSection: (index: Int?, title: String, body: String) -> Unit,
    val onDeleteMemoryProfileSection: (Int) -> Unit,
    val onClearMemoryProfile: () -> Unit
)

data class SetelanNotifDeviceState(
    val notifHabitEnabled: Boolean,
    val notifTodoEnabled: Boolean,
    val notifHabitTime: String,
    val notifTodoTime: String,
    val proactiveNotifEnabled: Boolean,
    val proactiveFinanceEnabled: Boolean,
    val proactiveHabitsEnabled: Boolean,
    val proactiveReflectionEnabled: Boolean,
    val proactiveIdeasEnabled: Boolean,
    val proactiveCalendarEnabled: Boolean,
    val proactiveQuietStart: String,
    val proactiveQuietEnd: String,
    val deviceLocationOptIn: Boolean,
    val twsAssistDirectCallEnabled: Boolean,
    val callBackgroundEnabled: Boolean,
    val callTwsMicMode: TwsMicMode,
    val callSttMode: CallSttMode
)

data class SetelanNotifDeviceActions(
    val onSetNotifHabitEnabled: (Boolean) -> Unit,
    val onSetNotifTodoEnabled: (Boolean) -> Unit,
    val onSetNotifTimes: (String, String) -> Unit,
    val onTestNotification: () -> Unit,
    val onSetProactiveNotifEnabled: (Boolean) -> Unit,
    val onSetProactiveCategoryEnabled: (ProactiveCategory, Boolean) -> Unit,
    val onSetProactiveQuietHours: (String, String) -> Unit,
    val onTestProactiveCheck: () -> Unit,
    val onSetDeviceLocationOptIn: (Boolean) -> Unit,
    val onSetTwsAssistDirectCallEnabled: (Boolean) -> Unit,
    val onSetCallBackgroundEnabled: (Boolean) -> Unit,
    val onSetCallTwsMicMode: (TwsMicMode) -> Unit,
    val onSetCallSttMode: (CallSttMode) -> Unit
)

data class SetelanBackupResetState(
    val lastBackupLabel: String,
    val cloudState: CloudBackupUiState
)

data class SetelanBackupResetActions(
    val onExportZip: suspend () -> ByteArray,
    val onImportZip: suspend (ByteArray, Boolean, String?) -> EcosystemZipImportResult,
    val onConnectCloud: suspend () -> CloudAuthResult,
    val onHandleCloudAuthIntent: suspend (Intent?) -> CloudAuthResult,
    val onDisconnectCloud: () -> Unit,
    val onRefreshCloudInfo: suspend () -> Unit,
    val onCloudBackupNow: suspend () -> String,
    val onPrepareCloudRestore: suspend () -> CloudRestoreFetchResult,
    val onDecryptCloudBytes: (ByteArray, String) -> Result<ByteArray>,
    val onSetCloudAutoSchedule: (String, Boolean) -> Unit,
    val onSetCloudPassphrase: (String) -> Unit,
    val onShowBanner: (String) -> Unit,
    val onResetKronik: () -> Unit,
    val onResetLinkku: () -> Unit,
    val onResetCuciMoney: () -> Unit,
    val onResetIdeku: () -> Unit,
    val onResetDailyOs: () -> Unit,
    val onResetAssistantData: () -> Unit,
    val onResetAllData: () -> Unit
)

data class SetelanActionsBundle(
    val appearance: SetelanAppearanceActions,
    val aiVoice: SetelanAiVoiceActions,
    val memorySkills: SetelanMemorySkillsActions,
    val notifDevice: SetelanNotifDeviceActions,
    val backupReset: SetelanBackupResetActions
)

fun buildSetelanAppearanceState(state: AsistenUiState): SetelanAppearanceState = SetelanAppearanceState(
    profileName = state.profileName,
    themeMode = state.themeMode,
    remCostume = state.remCostume,
    availableCostumes = state.availableCostumes,
    isImportingCostume = state.isImportingCostume,
    describingCostumeId = state.describingCostumeId,
    includeCostumesInManualBackup = state.includeCostumesInManualBackup,
    includeCostumesInCloudBackup = state.includeCostumesInCloudBackup,
    stageWallpaperFile = state.stageWallpaperFile,
    stageWallpaperDim = state.stageWallpaperDim,
    stageSchedule = state.stageSchedule,
    activeScheduleSlotId = state.activeScheduleSlotId,
    stageParticleEffect = state.stageParticleEffect,
    stageParticleDensity = state.stageParticleDensity,
    ambientState = state.ambientState
)

fun buildSetelanAiVoiceState(state: AsistenUiState): SetelanAiVoiceState = SetelanAiVoiceState(
    aiConfig = state.aiConfig,
    apiConnectionOk = state.apiConnectionOk,
    apiConnectionLabel = state.apiConnectionLabel,
    isTestingApi = state.isTestingApi,
    toolCallMode = state.toolCallMode,
    maxTokensPreset = state.maxTokensPreset,
    customStyleInstructions = state.customStyleInstructions,
    ttsEngineMode = state.ttsEngineMode,
    inspectedTtsProvider = state.inspectedTtsProvider,
    isTestingTts = state.isTestingTts,
    ttsStatusOk = state.ttsStatusOk,
    ttsStatusMessage = state.ttsStatusMessage,
    localPiperStatus = state.localPiperStatus,
    isImportingLocalPiper = state.isImportingLocalPiper,
    localPiperError = state.localPiperError,
    localPiperTestStatusOk = state.localPiperTestStatusOk,
    localPiperTestMessage = state.localPiperTestMessage
)

fun buildSetelanMemorySkillsState(state: AsistenUiState): SetelanMemorySkillsState = SetelanMemorySkillsState(
    memories = state.memories,
    summaries = state.summaries,
    memoryProfile = state.memoryProfile,
    isSynthesizingMemoryProfile = state.isSynthesizingMemoryProfile,
    autoLearnMemory = state.autoLearnMemory,
    isLearningMemory = state.isLearningMemory,
    kgNodeCount = state.kgNodes.size,
    kgEdgeCount = state.kgEdges.size,
    kgMicroQuestionsEnabled = state.kgMicroQuestionsEnabled,
    skillsEnabled = state.skillsEnabled,
    skills = state.skills,
    skillReferencesBySkillId = state.skillReferencesBySkillId,
    linkedSkillFolderName = state.linkedSkillFolderName,
    lastSkillSyncLabel = state.lastSkillSyncLabel,
    isSyncingSkills = state.isSyncingSkills,
    kgWeeklyReflectionEnabled = state.kgWeeklyReflectionEnabled,
    kgWeeklyReflectionDay = state.kgWeeklyReflectionDay,
    kgWeeklyReflectionTime = state.kgWeeklyReflectionTime
)

fun buildSetelanNotifDeviceState(
    state: AsistenUiState,
    dailyOsNotifTimes: Pair<String, String>
): SetelanNotifDeviceState = SetelanNotifDeviceState(
    notifHabitEnabled = state.notifHabitEnabled,
    notifTodoEnabled = state.notifTodoEnabled,
    notifHabitTime = dailyOsNotifTimes.first,
    notifTodoTime = dailyOsNotifTimes.second,
    proactiveNotifEnabled = state.proactiveNotifEnabled,
    proactiveFinanceEnabled = state.proactiveFinanceEnabled,
    proactiveHabitsEnabled = state.proactiveHabitsEnabled,
    proactiveReflectionEnabled = state.proactiveReflectionEnabled,
    proactiveIdeasEnabled = state.proactiveIdeasEnabled,
    proactiveCalendarEnabled = state.proactiveCalendarEnabled,
    proactiveQuietStart = state.proactiveQuietStart,
    proactiveQuietEnd = state.proactiveQuietEnd,
    deviceLocationOptIn = state.deviceLocationOptIn,
    twsAssistDirectCallEnabled = state.twsAssistDirectCallEnabled,
    callBackgroundEnabled = state.callBackgroundEnabled,
    callTwsMicMode = state.callTwsMicMode,
    callSttMode = state.callSttMode
)

fun buildSetelanBackupResetState(state: AsistenUiState): SetelanBackupResetState = SetelanBackupResetState(
    lastBackupLabel = state.lastBackupLabel,
    cloudState = state.cloudState
)

fun buildSetelanActions(vm: AsistenViewModel): SetelanActionsBundle = SetelanActionsBundle(
    appearance = buildSetelanAppearanceActions(vm),
    aiVoice = buildSetelanAiVoiceActions(vm),
    memorySkills = buildSetelanMemorySkillsActions(vm),
    notifDevice = buildSetelanNotifDeviceActions(vm),
    backupReset = buildSetelanBackupResetActions(vm)
)

private fun buildSetelanAppearanceActions(vm: AsistenViewModel): SetelanAppearanceActions = SetelanAppearanceActions(
    onUpdateProfileName = vm::setProfileName,
    onSetThemeMode = vm::setThemeMode,
    onSetRemCostume = vm::setRemCostume,
    onImportCostumeZip = vm::importCostumeZip,
    onRenameCostume = vm::renameCostume,
    onUpdateCostumeDescription = vm::updateCostumeDescription,
    onAnalyzeCostume = vm::analyzeCostumeDescription,
    onDeleteCostume = vm::deleteCostume,
    onSetIncludeCostumesInManualBackup = vm::setIncludeCostumesInManualBackup,
    onSetIncludeCostumesInCloudBackup = vm::setIncludeCostumesInCloudBackup,
    onPickStageWallpaper = vm::setStageWallpaper,
    onChangeStageWallpaperDim = vm::setStageWallpaperDim,
    onResetStageWallpaper = vm::clearStageWallpaper,
    onToggleWallpaperSchedule = vm::setWallpaperScheduleEnabled,
    onToggleCostumeSchedule = vm::setCostumeScheduleEnabled,
    onSetStageScheduleSlotTime = vm::setStageScheduleSlotTime,
    onSetStageScheduleSlotWallpaper = vm::setStageScheduleSlotWallpaper,
    onClearStageScheduleSlotWallpaper = vm::clearStageScheduleSlotWallpaper,
    onSetStageScheduleSlotCostume = vm::setStageScheduleSlotCostume,
    onSetStageParticleEffect = vm::setStageParticleEffect,
    onSetStageParticleDensity = vm::setStageParticleDensity,
    onToggleParticleSchedule = vm::setParticleScheduleEnabled,
    onSetStageScheduleSlotParticle = vm::setStageScheduleSlotParticle,
    onToggleAmbientPlaying = vm::toggleAmbientPlaying,
    onSetAmbientChannelVolume = vm::setAmbientChannelVolume,
    onApplyAmbientPreset = vm::applyAmbientPreset,
    onSaveCustomAmbientMix = vm::saveCustomAmbientMix,
    onDeleteCustomAmbientMix = vm::deleteCustomAmbientMix,
    onSetAmbientTimerMinutes = vm::setAmbientTimerMinutes,
    onResetAmbientVolumes = vm::resetAmbientVolumes,
    onImportCustomAmbientMusic = vm::importCustomAmbientMusic,
    onClearCustomAmbientMusic = vm::clearCustomAmbientMusic
)

private fun buildSetelanAiVoiceActions(vm: AsistenViewModel): SetelanAiVoiceActions = SetelanAiVoiceActions(
    onGetAiConfigValue = vm::getAiConfigValue,
    onSaveAiConfigValue = vm::saveAiConfigValue,
    onTestApiConnection = vm::testApiConnection,
    onSetToolCallMode = vm::setToolCallMode,
    onSetMaxTokensPreset = vm::setMaxTokensPreset,
    onSaveCustomStyleInstructions = vm::setCustomStyleInstructions,
    onSelectLlmProfile = vm::setActiveLlmProfile,
    onSetTtsEngineMode = vm::setTtsEngineMode,
    onSelectInspectedTtsProvider = vm::selectInspectedTtsProvider,
    onGetTtsFieldValue = vm::getTtsFieldValue,
    onSaveTtsFieldValue = vm::saveTtsFieldValue,
    onTestCloudTtsVoice = vm::testCloudTtsVoice,
    onImportLocalPiperZip = vm::importLocalPiperModel,
    onDeleteLocalPiperModel = vm::deleteLocalPiperModel,
    onTestLocalPiperVoice = vm::testLocalPiperVoice,
    onTestLocalPiperBilingualVoice = vm::testLocalPiperBilingualVoice
)

private fun buildSetelanMemorySkillsActions(vm: AsistenViewModel): SetelanMemorySkillsActions = SetelanMemorySkillsActions(
    onToggleAutoLearn = vm::setAutoLearnMemory,
    onToggleKgMicroQuestions = vm::setKgMicroQuestionsEnabled,
    onToggleSkillsEnabled = vm::setSkillsEnabled,
    onPickSkillFolder = vm::linkSkillFolder,
    onSyncSkillsNow = vm::syncExternalSkillsNow,
    onUnlinkSkillFolder = vm::unlinkSkillFolder,
    onToggleSingleSkill = vm::toggleSkillEnabled,
    onSaveManualSkill = vm::saveManualSkill,
    onForkSkillToInternal = vm::forkSkillToInternal,
    onDeleteInternalSkill = vm::deleteInternalSkill,
    onSaveInternalReference = vm::saveInternalReferenceFile,
    onDeleteInternalReference = vm::deleteInternalReferenceFile,
    onParseMarkdownCandidate = vm::parseMarkdownImportCandidate,
    onImportNewSkillFromCandidate = vm::importNewSkillFromCandidate,
    onImportReferenceFromCandidate = vm::importReferenceFromCandidate,
    onToggleKgWeeklyReflection = vm::setKgWeeklyReflectionEnabled,
    onSetKgWeeklyReflectionSchedule = vm::setKgWeeklyReflectionSchedule,
    onAddManualMemory = vm::addManualMemory,
    onEditMemory = vm::editMemory,
    onSetMemoryDeprecated = vm::setMemoryDeprecated,
    onDeleteMemory = vm::deleteMemory,
    onDeleteSummary = vm::deleteSummary,
    onCleanupNoisyMemories = vm::cleanupNoisyMemories,
    onClearMemories = vm::clearAllMemories,
    onRefreshMemoryProfile = { vm.refreshMemoryProfile(force = true) },
    onSaveMemoryProfileSection = vm::saveMemoryProfileSection,
    onDeleteMemoryProfileSection = vm::deleteMemoryProfileSection,
    onClearMemoryProfile = { vm.clearMemoryProfile(showBanner = true) }
)

private fun buildSetelanNotifDeviceActions(vm: AsistenViewModel): SetelanNotifDeviceActions = SetelanNotifDeviceActions(
    onSetNotifHabitEnabled = vm::setNotifHabitEnabled,
    onSetNotifTodoEnabled = vm::setNotifTodoEnabled,
    onSetNotifTimes = vm::setNotifTimes,
    onTestNotification = vm::triggerTestNotification,
    onSetProactiveNotifEnabled = vm::setProactiveNotifEnabled,
    onSetProactiveCategoryEnabled = vm::setProactiveCategoryEnabled,
    onSetProactiveQuietHours = vm::setProactiveQuietHours,
    onTestProactiveCheck = vm::triggerProactiveCheckNow,
    onSetDeviceLocationOptIn = vm::setDeviceLocationOptIn,
    onSetTwsAssistDirectCallEnabled = vm::setTwsAssistDirectCallEnabled,
    onSetCallBackgroundEnabled = vm::setCallBackgroundEnabled,
    onSetCallTwsMicMode = vm::setCallTwsMicMode,
    onSetCallSttMode = vm::setCallSttMode
)

private fun buildSetelanBackupResetActions(vm: AsistenViewModel): SetelanBackupResetActions = SetelanBackupResetActions(
    onExportZip = vm::buildEcosystemZipBytes,
    onImportZip = vm::importEcosystemZipBytes,
    onConnectCloud = vm::connectGoogleDrive,
    onHandleCloudAuthIntent = vm::handleGoogleDriveAuthIntent,
    onDisconnectCloud = vm::disconnectGoogleDrive,
    onRefreshCloudInfo = vm::refreshCloudRemoteInfo,
    onCloudBackupNow = vm::backupToCloudNow,
    onPrepareCloudRestore = vm::prepareCloudRestore,
    onDecryptCloudBytes = vm::decryptCloudBytesWithPassphrase,
    onSetCloudAutoSchedule = vm::setCloudAutoSchedule,
    onSetCloudPassphrase = vm::setCloudPassphrase,
    onShowBanner = vm::showBannerMessage,
    onResetKronik = vm::resetKronikData,
    onResetLinkku = vm::resetLinkkuData,
    onResetCuciMoney = vm::resetCuciMoneyData,
    onResetIdeku = vm::resetIdekuData,
    onResetDailyOs = vm::resetDailyOsData,
    onResetAssistantData = vm::resetAssistantData,
    onResetAllData = vm::resetAllEcosystemData
)
