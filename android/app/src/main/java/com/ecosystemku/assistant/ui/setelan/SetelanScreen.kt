package com.ecosystemku.assistant.ui.setelan

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Settings
import com.ecosystemku.assistant.data.audio.AmbientMixPreset
import com.ecosystemku.assistant.data.audio.AmbientUiState
import com.ecosystemku.assistant.ui.asisten.AmbientMixerSheet
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ecosystemku.assistant.BuildConfig
import com.ecosystemku.assistant.data.audio.CallSttMode
import com.ecosystemku.assistant.data.audio.LocalPiperModelStatus
import com.ecosystemku.assistant.data.audio.TtsEngineMode
import com.ecosystemku.assistant.data.audio.TtsProviderId
import com.ecosystemku.assistant.data.audio.TtsProviderRegistry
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
import com.ecosystemku.assistant.device.AndroidDeviceBridge
import com.ecosystemku.assistant.notifications.DailyOsNotificationHelper
import com.ecosystemku.assistant.notifications.ProactiveCategory
import com.ecosystemku.assistant.ui.components.RemAlertDialog
import com.ecosystemku.assistant.ui.components.RemAlertTone
import com.ecosystemku.assistant.ui.components.RemInputDialog
import com.ecosystemku.assistant.ui.components.RemTimePickerDialog
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.AppCuciMoney
import com.ecosystemku.assistant.ui.theme.AppDailyOs
import com.ecosystemku.assistant.ui.theme.AppIdeKu
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.EditorialSerif
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.SemanticSuccess
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.UiSans
import java.io.File
import java.time.LocalDate
import java.util.Calendar
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SetelanSubPage(
    val title: String,
    val subtitle: String
) {
    AI_SUARA("AI & Suara", "Model LLM, mode tool, max_tokens, & TTS"),
    PANGGUNG_SUASANA("Panggung & Suasana", "Jadwal 4 slot, partikel, & suara alam"),
    KEAHLIAN_REFERENSI("Keahlian & Referensi", "Skill dinamis, folder HP, & referensi Markdown"),
    MEMORI_KG("Memori & Otak Digital", "Auto-learn, fakta personal, ringkasan, & KG"),
    NOTIFIKASI_IZIN("Notifikasi & Izin", "Pengingat Daily OS, proaktif, & akses perangkat"),
    BACKUP_DATA("Backup & Data", "Export/Import ZIP v3, Drive, & reset aplikasi")
}

/**
 * Tab 3 — Setelan (Hub Ringkas + Sub-Halaman Kategori).
 *
 * Bagian sub-halaman (`SetelanSkillsPage`, `SetelanMemoriKgPage`, `SetelanAiSuaraPage`,
 * `SetelanPanggungSuasanaPage`, `SetelanNotifIzinPage`, `SetelanBackupDataPage`) dan dialog
 * detail (`SetelanMemoryDialogs`, `SetelanCloudBackupDialog`) dipisah ke file masing-masing di package ini.
 */
@Composable
fun SetelanScreen(
    appearance: SetelanAppearanceState,
    aiVoice: SetelanAiVoiceState,
    memorySkills: SetelanMemorySkillsState,
    notifDevice: SetelanNotifDeviceState,
    backupReset: SetelanBackupResetState,
    appearanceActions: SetelanAppearanceActions,
    aiVoiceActions: SetelanAiVoiceActions,
    memorySkillsActions: SetelanMemorySkillsActions,
    notifDeviceActions: SetelanNotifDeviceActions,
    backupResetActions: SetelanBackupResetActions,
    onOpenKnowledgeGraph: () -> Unit,
    onStartSkillCreator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profileName = appearance.profileName
    val themeMode = appearance.themeMode
    val remCostume = appearance.remCostume
    val availableCostumes = appearance.availableCostumes
    val isImportingCostume = appearance.isImportingCostume
    val describingCostumeId = appearance.describingCostumeId
    val includeCostumesInManualBackup = appearance.includeCostumesInManualBackup
    val includeCostumesInCloudBackup = appearance.includeCostumesInCloudBackup
    val stageWallpaperFile = appearance.stageWallpaperFile
    val stageWallpaperDim = appearance.stageWallpaperDim
    val stageSchedule = appearance.stageSchedule
    val activeScheduleSlotId = appearance.activeScheduleSlotId
    val stageParticleEffect = appearance.stageParticleEffect
    val stageParticleDensity = appearance.stageParticleDensity
    val ambientState = appearance.ambientState

    val aiConfig = aiVoice.aiConfig
    val apiConnectionOk = aiVoice.apiConnectionOk
    val apiConnectionLabel = aiVoice.apiConnectionLabel
    val isTestingApi = aiVoice.isTestingApi
    val toolCallMode = aiVoice.toolCallMode
    val maxTokensPreset = aiVoice.maxTokensPreset
    val customStyleInstructions = aiVoice.customStyleInstructions
    val ttsEngineMode = aiVoice.ttsEngineMode
    val inspectedTtsProvider = aiVoice.inspectedTtsProvider
    val isTestingTts = aiVoice.isTestingTts
    val ttsStatusOk = aiVoice.ttsStatusOk
    val ttsStatusMessage = aiVoice.ttsStatusMessage
    val localPiperStatus = aiVoice.localPiperStatus
    val isImportingLocalPiper = aiVoice.isImportingLocalPiper
    val localPiperError = aiVoice.localPiperError
    val localPiperTestStatusOk = aiVoice.localPiperTestStatusOk
    val localPiperTestMessage = aiVoice.localPiperTestMessage

    val memories = memorySkills.memories
    val summaries = memorySkills.summaries
    val memoryProfile = memorySkills.memoryProfile
    val isSynthesizingMemoryProfile = memorySkills.isSynthesizingMemoryProfile
    val autoLearnMemory = memorySkills.autoLearnMemory
    val isLearningMemory = memorySkills.isLearningMemory
    val kgNodeCount = memorySkills.kgNodeCount
    val kgEdgeCount = memorySkills.kgEdgeCount
    val kgMicroQuestionsEnabled = memorySkills.kgMicroQuestionsEnabled
    val skillsEnabled = memorySkills.skillsEnabled
    val skills = memorySkills.skills
    val skillReferencesBySkillId = memorySkills.skillReferencesBySkillId
    val linkedSkillFolderName = memorySkills.linkedSkillFolderName
    val lastSkillSyncLabel = memorySkills.lastSkillSyncLabel
    val isSyncingSkills = memorySkills.isSyncingSkills
    val kgWeeklyReflectionEnabled = memorySkills.kgWeeklyReflectionEnabled
    val kgWeeklyReflectionDay = memorySkills.kgWeeklyReflectionDay
    val kgWeeklyReflectionTime = memorySkills.kgWeeklyReflectionTime

    val notifHabitEnabled = notifDevice.notifHabitEnabled
    val notifTodoEnabled = notifDevice.notifTodoEnabled
    val notifHabitTime = notifDevice.notifHabitTime
    val notifTodoTime = notifDevice.notifTodoTime
    val proactiveNotifEnabled = notifDevice.proactiveNotifEnabled
    val proactiveFinanceEnabled = notifDevice.proactiveFinanceEnabled
    val proactiveHabitsEnabled = notifDevice.proactiveHabitsEnabled
    val proactiveReflectionEnabled = notifDevice.proactiveReflectionEnabled
    val proactiveIdeasEnabled = notifDevice.proactiveIdeasEnabled
    val proactiveCalendarEnabled = notifDevice.proactiveCalendarEnabled
    val proactiveQuietStart = notifDevice.proactiveQuietStart
    val proactiveQuietEnd = notifDevice.proactiveQuietEnd
    val deviceLocationOptIn = notifDevice.deviceLocationOptIn
    val twsAssistDirectCallEnabled = notifDevice.twsAssistDirectCallEnabled
    val callBackgroundEnabled = notifDevice.callBackgroundEnabled
    val callTwsMicMode = notifDevice.callTwsMicMode
    val callSttMode = notifDevice.callSttMode

    val lastBackupLabel = backupReset.lastBackupLabel
    val cloudState = backupReset.cloudState

    val onUpdateProfileName = appearanceActions.onUpdateProfileName
    val onSetThemeMode = appearanceActions.onSetThemeMode
    val onSetRemCostume = appearanceActions.onSetRemCostume
    val onImportCostumeZip = appearanceActions.onImportCostumeZip
    val onRenameCostume = appearanceActions.onRenameCostume
    val onUpdateCostumeDescription = appearanceActions.onUpdateCostumeDescription
    val onAnalyzeCostume = appearanceActions.onAnalyzeCostume
    val onDeleteCostume = appearanceActions.onDeleteCostume
    val onSetIncludeCostumesInManualBackup = appearanceActions.onSetIncludeCostumesInManualBackup
    val onSetIncludeCostumesInCloudBackup = appearanceActions.onSetIncludeCostumesInCloudBackup
    val onPickStageWallpaper = appearanceActions.onPickStageWallpaper
    val onChangeStageWallpaperDim = appearanceActions.onChangeStageWallpaperDim
    val onResetStageWallpaper = appearanceActions.onResetStageWallpaper
    val onToggleWallpaperSchedule = appearanceActions.onToggleWallpaperSchedule
    val onToggleCostumeSchedule = appearanceActions.onToggleCostumeSchedule
    val onSetStageScheduleSlotTime = appearanceActions.onSetStageScheduleSlotTime
    val onSetStageScheduleSlotWallpaper = appearanceActions.onSetStageScheduleSlotWallpaper
    val onClearStageScheduleSlotWallpaper = appearanceActions.onClearStageScheduleSlotWallpaper
    val onSetStageScheduleSlotCostume = appearanceActions.onSetStageScheduleSlotCostume
    val onSetStageParticleEffect = appearanceActions.onSetStageParticleEffect
    val onSetStageParticleDensity = appearanceActions.onSetStageParticleDensity
    val onToggleParticleSchedule = appearanceActions.onToggleParticleSchedule
    val onSetStageScheduleSlotParticle = appearanceActions.onSetStageScheduleSlotParticle
    val onToggleAmbientPlaying = appearanceActions.onToggleAmbientPlaying
    val onSetAmbientChannelVolume = appearanceActions.onSetAmbientChannelVolume
    val onApplyAmbientPreset = appearanceActions.onApplyAmbientPreset
    val onSaveCustomAmbientMix = appearanceActions.onSaveCustomAmbientMix
    val onDeleteCustomAmbientMix = appearanceActions.onDeleteCustomAmbientMix
    val onSetAmbientTimerMinutes = appearanceActions.onSetAmbientTimerMinutes
    val onResetAmbientVolumes = appearanceActions.onResetAmbientVolumes
    val onImportCustomAmbientMusic = appearanceActions.onImportCustomAmbientMusic
    val onClearCustomAmbientMusic = appearanceActions.onClearCustomAmbientMusic

    val onGetAiConfigValue = aiVoiceActions.onGetAiConfigValue
    val onSaveAiConfigValue = aiVoiceActions.onSaveAiConfigValue
    val onTestApiConnection = aiVoiceActions.onTestApiConnection
    val onSetToolCallMode = aiVoiceActions.onSetToolCallMode
    val onSetMaxTokensPreset = aiVoiceActions.onSetMaxTokensPreset
    val onSaveCustomStyleInstructions = aiVoiceActions.onSaveCustomStyleInstructions
    val onSelectLlmProfile = aiVoiceActions.onSelectLlmProfile
    val onSetTtsEngineMode = aiVoiceActions.onSetTtsEngineMode
    val onSelectInspectedTtsProvider = aiVoiceActions.onSelectInspectedTtsProvider
    val onGetTtsFieldValue = aiVoiceActions.onGetTtsFieldValue
    val onSaveTtsFieldValue = aiVoiceActions.onSaveTtsFieldValue
    val onTestCloudTtsVoice = aiVoiceActions.onTestCloudTtsVoice
    val onImportLocalPiperZip = aiVoiceActions.onImportLocalPiperZip
    val onDeleteLocalPiperModel = aiVoiceActions.onDeleteLocalPiperModel
    val onTestLocalPiperVoice = aiVoiceActions.onTestLocalPiperVoice
    val onTestLocalPiperBilingualVoice = aiVoiceActions.onTestLocalPiperBilingualVoice

    val onToggleAutoLearn = memorySkillsActions.onToggleAutoLearn
    val onToggleKgMicroQuestions = memorySkillsActions.onToggleKgMicroQuestions
    val onToggleSkillsEnabled = memorySkillsActions.onToggleSkillsEnabled
    val onPickSkillFolder = memorySkillsActions.onPickSkillFolder
    val onSyncSkillsNow = memorySkillsActions.onSyncSkillsNow
    val onUnlinkSkillFolder = memorySkillsActions.onUnlinkSkillFolder
    val onToggleSingleSkill = memorySkillsActions.onToggleSingleSkill
    val onSaveManualSkill = memorySkillsActions.onSaveManualSkill
    val onForkSkillToInternal = memorySkillsActions.onForkSkillToInternal
    val onDeleteInternalSkill = memorySkillsActions.onDeleteInternalSkill
    val onSaveInternalReference = memorySkillsActions.onSaveInternalReference
    val onDeleteInternalReference = memorySkillsActions.onDeleteInternalReference
    val onParseMarkdownCandidate = memorySkillsActions.onParseMarkdownCandidate
    val onImportNewSkillFromCandidate = memorySkillsActions.onImportNewSkillFromCandidate
    val onImportReferenceFromCandidate = memorySkillsActions.onImportReferenceFromCandidate
    val onToggleKgWeeklyReflection = memorySkillsActions.onToggleKgWeeklyReflection
    val onSetKgWeeklyReflectionSchedule = memorySkillsActions.onSetKgWeeklyReflectionSchedule
    val onAddManualMemory = memorySkillsActions.onAddManualMemory
    val onEditMemory = memorySkillsActions.onEditMemory
    val onSetMemoryDeprecated = memorySkillsActions.onSetMemoryDeprecated
    val onDeleteMemory = memorySkillsActions.onDeleteMemory
    val onDeleteSummary = memorySkillsActions.onDeleteSummary
    val onCleanupNoisyMemories = memorySkillsActions.onCleanupNoisyMemories
    val onClearMemories = memorySkillsActions.onClearMemories
    val onRefreshMemoryProfile = memorySkillsActions.onRefreshMemoryProfile
    val onSaveMemoryProfileSection = memorySkillsActions.onSaveMemoryProfileSection
    val onDeleteMemoryProfileSection = memorySkillsActions.onDeleteMemoryProfileSection
    val onClearMemoryProfile = memorySkillsActions.onClearMemoryProfile

    val onSetNotifHabitEnabled = notifDeviceActions.onSetNotifHabitEnabled
    val onSetNotifTodoEnabled = notifDeviceActions.onSetNotifTodoEnabled
    val onSetNotifTimes = notifDeviceActions.onSetNotifTimes
    val onTestNotification = notifDeviceActions.onTestNotification
    val onSetProactiveNotifEnabled = notifDeviceActions.onSetProactiveNotifEnabled
    val onSetProactiveCategoryEnabled = notifDeviceActions.onSetProactiveCategoryEnabled
    val onSetProactiveQuietHours = notifDeviceActions.onSetProactiveQuietHours
    val onTestProactiveCheck = notifDeviceActions.onTestProactiveCheck
    val onSetDeviceLocationOptIn = notifDeviceActions.onSetDeviceLocationOptIn
    val onSetTwsAssistDirectCallEnabled = notifDeviceActions.onSetTwsAssistDirectCallEnabled
    val onSetCallBackgroundEnabled = notifDeviceActions.onSetCallBackgroundEnabled
    val onSetCallTwsMicMode = notifDeviceActions.onSetCallTwsMicMode
    val onSetCallSttMode = notifDeviceActions.onSetCallSttMode

    val onExportZip = backupResetActions.onExportZip
    val onImportZip = backupResetActions.onImportZip
    val onConnectCloud = backupResetActions.onConnectCloud
    val onHandleCloudAuthIntent = backupResetActions.onHandleCloudAuthIntent
    val onDisconnectCloud = backupResetActions.onDisconnectCloud
    val onRefreshCloudInfo = backupResetActions.onRefreshCloudInfo
    val onCloudBackupNow = backupResetActions.onCloudBackupNow
    val onPrepareCloudRestore = backupResetActions.onPrepareCloudRestore
    val onDecryptCloudBytes = backupResetActions.onDecryptCloudBytes
    val onSetCloudAutoSchedule = backupResetActions.onSetCloudAutoSchedule
    val onSetCloudPassphrase = backupResetActions.onSetCloudPassphrase
    val onShowBanner = backupResetActions.onShowBanner
    val onResetKronik = backupResetActions.onResetKronik
    val onResetLinkku = backupResetActions.onResetLinkku
    val onResetCuciMoney = backupResetActions.onResetCuciMoney
    val onResetIdeku = backupResetActions.onResetIdeku
    val onResetDailyOs = backupResetActions.onResetDailyOs
    val onResetAssistantData = backupResetActions.onResetAssistantData
    val onResetAllData = backupResetActions.onResetAllData

    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) onPickStageWallpaper(uri)
    }

    var pendingWallpaperSlotId by rememberSaveable { mutableStateOf<String?>(null) }
    val slotWallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val slotId = pendingWallpaperSlotId
        pendingWallpaperSlotId = null
        if (uri != null && slotId != null) {
            onSetStageScheduleSlotWallpaper(slotId, uri)
        }
    }

    var pendingImportTargetSkillId by remember { mutableStateOf<String?>(null) }
    var pendingImportCandidate by remember { mutableStateOf<MarkdownImportCandidate?>(null) }
    var editingSkillTarget by remember { mutableStateOf<SkillUiItem?>(null) }
    var showCreateManualSkillDialog by remember { mutableStateOf(false) }

    val skillFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) onPickSkillFolder(uri)
    }

    val skillMarkdownImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val cand = onParseMarkdownCandidate(uri)
                if (cand == null) {
                    onShowBanner("File .md kosong atau gagal dibaca")
                    return@launch
                }
                val directTarget = pendingImportTargetSkillId
                pendingImportTargetSkillId = null
                if (directTarget != null) {
                    onImportReferenceFromCandidate(directTarget, cand)
                } else {
                    pendingImportCandidate = cand
                }
            }
        } else {
            pendingImportTargetSkillId = null
        }
    }

    val cloudAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            scope.launch {
                when (val authRes = onHandleCloudAuthIntent(res.data)) {
                    is CloudAuthResult.Authorized -> onShowBanner("Google Drive berhasil dihubungkan")
                    is CloudAuthResult.Failure -> onShowBanner(authRes.message)
                    is CloudAuthResult.NeedsResolution -> onShowBanner("Izin Google Drive belum selesai")
                }
            }
        } else {
            onShowBanner("Otorisasi Google Drive dibatalkan")
        }
    }

    var activeSubPage by remember { mutableStateOf<SetelanSubPage?>(null) }
    var showAmbientMixerSheet by remember { mutableStateOf(false) }
    BackHandler(enabled = activeSubPage != null) {
        activeSubPage = null
    }

    var showProfileDialog by remember { mutableStateOf(false) }
    var profileInput by remember(profileName) { mutableStateOf(profileName) }
    var showMemoryProfileDialog by remember { mutableStateOf(false) }
    var showMemoryManagerDialog by remember { mutableStateOf(false) }
    var showCloudBackupDialog by remember { mutableStateOf(false) }

    var editingAiField by remember { mutableStateOf<AiConfigField?>(null) }
    var aiFieldInput by remember { mutableStateOf("") }
    var showCustomStyleDialog by remember { mutableStateOf(false) }
    var customStyleInput by remember { mutableStateOf("") }
    var editingTtsField by remember { mutableStateOf<Pair<TtsProviderId, TtsFieldKind>?>(null) }
    var ttsFieldInput by remember { mutableStateOf("") }

    var showImportModeDialog by remember { mutableStateOf(false) }
    var importReplaceMode by remember { mutableStateOf(false) }
    var pendingPinPayload by remember { mutableStateOf<EcosystemZipImportResult.NeedsPin?>(null) }
    var pinInput by remember { mutableStateOf("") }

    var pendingResetTarget by remember { mutableStateOf<String?>(null) }
    var hasNotifPerm by remember {
        mutableStateOf(DailyOsNotificationHelper.hasNotificationPermission(context))
    }
    var hasCalPerm by remember {
        mutableStateOf(AndroidDeviceBridge.hasCalendarPermission(context))
    }
    var hasLocPerm by remember {
        mutableStateOf(AndroidDeviceBridge.hasLocationPermission(context))
    }
    var hasMicPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var isDefaultAssist by remember {
        mutableStateOf(AndroidDeviceBridge.isDefaultDigitalAssistant(context))
    }
    var hasBatteryIgnore by remember {
        mutableStateOf(AndroidDeviceBridge.isIgnoringBatteryOptimizations(context))
    }
    var pendingTestAfterPerm by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = DailyOsNotificationHelper.hasNotificationPermission(context)
                hasCalPerm = AndroidDeviceBridge.hasCalendarPermission(context)
                hasLocPerm = AndroidDeviceBridge.hasLocationPermission(context)
                hasMicPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                isDefaultAssist = AndroidDeviceBridge.isDefaultDigitalAssistant(context)
                hasBatteryIgnore = AndroidDeviceBridge.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
        if (granted && pendingTestAfterPerm) {
            pendingTestAfterPerm = false
            onTestNotification()
        } else if (!granted) {
            pendingTestAfterPerm = false
            onShowBanner("Izin notifikasi ditolak di pengaturan perangkat")
        }
    }

    val calPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCalPerm = granted
        onShowBanner(if (granted) "Izin Kalender aktif untuk Rem" else "Izin Kalender ditolak")
    }

    val locPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocPerm = granted
        if (granted) {
            onSetDeviceLocationOptIn(true)
            onShowBanner("Akses lokasi perkiraan aktif untuk Rem")
        } else {
            onSetDeviceLocationOptIn(false)
            onShowBanner("Izin lokasi ditolak di perangkat")
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPerm = granted
        onShowBanner(
            if (granted) "Izin mikrofon aktif untuk Mode Telepon & input suara"
            else "Izin mikrofon diperlukan untuk Mode Telepon & input suara"
        )
    }

    val assistRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        isDefaultAssist = AndroidDeviceBridge.isDefaultDigitalAssistant(context)
        if (isDefaultAssist) {
            onShowBanner("Asisten Rem aktif sebagai Asisten Digital Default")
        } else {
            onShowBanner("Pilih Asisten Rem di dialog sistem agar tahan tombol Home memanggil overlay")
        }
    }

    val batteryOptLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasBatteryIgnore = AndroidDeviceBridge.isIgnoringBatteryOptimizations(context)
        if (hasBatteryIgnore) {
            onShowBanner("Optimasi baterai dinonaktifkan untuk Rem")
        }
    }

    var activeTimePicker by remember { mutableStateOf<Triple<String, String, (String) -> Unit>?>(null) }

    fun pickTime(
        current: String,
        subtitle: String = "Rem akan mengingatkan $profileName setiap hari",
        onPicked: (String) -> Unit
    ) {
        activeTimePicker = Triple(current, subtitle, onPicked)
    }

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    activeTimePicker?.let { (initialTime, pickerSubtitle, onPicked) ->
        RemTimePickerDialog(
            initialTime = initialTime,
            subtitle = pickerSubtitle,
            onDismiss = { activeTimePicker = null },
            onConfirm = { formatted ->
                activeTimePicker = null
                onPicked(formatted)
            }
        )
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = runCatching { onExportZip() }.getOrNull()
                if (bytes == null || bytes.isEmpty()) {
                    onShowBanner("Gagal membuat file backup ZIP")
                    return@launch
                }
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(bytes)
                        } != null
                    }.getOrDefault(false)
                }
                if (ok) onShowBanner("Backup ZIP v3 berhasil disimpan")
                else onShowBanner("Gagal menulis file ZIP ke penyimpanan")
            }
        }
    }

    val importZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }.getOrNull()
                }
                if (bytes == null || bytes.isEmpty()) {
                    onShowBanner("Gagal membaca file ZIP yang dipilih")
                    return@launch
                }
                when (val res = onImportZip(bytes, importReplaceMode, null)) {
                    is EcosystemZipImportResult.Success -> onShowBanner(res.summary)
                    is EcosystemZipImportResult.Error -> onShowBanner(res.message)
                    is EcosystemZipImportResult.NeedsPin -> {
                        pinInput = ""
                        pendingPinPayload = res
                    }
                }
            }
        }
    }

    var showDeleteLocalPiperConfirm by remember { mutableStateOf(false) }
    var showManageCostumesDialog by remember { mutableStateOf(false) }
    val customCostumeCount = remember(availableCostumes) { availableCostumes.count { !it.isBuiltIn } }
    val customCostumeBytes = remember(availableCostumes) {
        availableCostumes.filter { !it.isBuiltIn }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    }

    val costumeZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportCostumeZip(uri)
        }
    }

    val localPiperZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportLocalPiperZip(uri)
        }
    }

    if (showDeleteLocalPiperConfirm) {
        RemAlertDialog(
            title = "Hapus Model Piper Lokal?",
            description = "Folder tts_models/rem_id akan dihapus dari penyimpanan aplikasi. Kamu bisa mengimpor ulang file .zip kapan saja.",
            confirmText = "Hapus Model",
            dismissText = "Batal",
            tone = RemAlertTone.DANGER,
            badgeIcon = Icons.Outlined.DeleteOutline,
            onConfirm = {
                showDeleteLocalPiperConfirm = false
                onDeleteLocalPiperModel()
            },
            onDismiss = { showDeleteLocalPiperConfirm = false }
        )
    }

    if (showProfileDialog) {
        RemInputDialog(
            subtitle = "Ubah Nama Profil",
            value = profileInput,
            onValueChange = { profileInput = it },
            placeholder = "Nama panggilan...",
            helperText = "Nama ini digunakan pada sapaan dashboard Apps dan panggilan Rem kepadamu.",
            maxLength = 40,
            confirmText = "Simpan",
            dismissText = "Batal",
            onConfirm = {
                onUpdateProfileName(profileInput)
                showProfileDialog = false
            },
            onDismiss = { showProfileDialog = false }
        )
    }

    editingAiField?.let { field ->
        RemInputDialog(
            subtitle = field.title,
            value = aiFieldInput,
            onValueChange = { aiFieldInput = it },
            placeholder = field.placeholder,
            helperText = field.helper,
            isSecret = field.isSecret,
            confirmText = "Simpan",
            dismissText = "Batal",
            destructiveActionText = if (aiFieldInput.isNotBlank()) "Hapus" else null,
            onDestructiveAction = if (aiFieldInput.isNotBlank()) {
                {
                    onSaveAiConfigValue(field, "")
                    editingAiField = null
                }
            } else null,
            onConfirm = {
                onSaveAiConfigValue(field, aiFieldInput)
                editingAiField = null
            },
            onDismiss = { editingAiField = null }
        )
    }

    if (showCustomStyleDialog) {
        RemInputDialog(
            subtitle = "Instruksi Gaya Tambahan",
            value = customStyleInput,
            onValueChange = { customStyleInput = it },
            placeholder = "Contoh: bicara lebih blak-blakan, santai, tanpa terlalu formal...",
            helperText = "Ditempel setelah persona bawaan Rem. Protokol teknis ([EXPR:...], [CHOICES:...], izin tulis modul, anti-mengarang) tetap terkunci.",
            maxLength = com.ecosystemku.assistant.domain.asisten.RemPromptBuilder.MAX_CUSTOM_STYLE_CHARS,
            singleLine = false,
            confirmText = "Simpan",
            dismissText = "Batal",
            destructiveActionText = if (customStyleInput.isNotBlank() || customStyleInstructions.isNotBlank()) "Kosongkan" else null,
            onDestructiveAction = if (customStyleInput.isNotBlank() || customStyleInstructions.isNotBlank()) {
                {
                    onSaveCustomStyleInstructions("")
                    showCustomStyleDialog = false
                }
            } else null,
            onConfirm = {
                onSaveCustomStyleInstructions(customStyleInput)
                showCustomStyleDialog = false
            },
            onDismiss = { showCustomStyleDialog = false }
        )
    }

    editingTtsField?.let { (providerId, kind) ->
        val spec = TtsProviderRegistry.get(providerId).spec
        val placeholder = when (kind) {
            TtsFieldKind.API_KEY -> spec.apiKeyPlaceholder
            TtsFieldKind.VOICE_ID -> spec.voiceIdPlaceholder
            TtsFieldKind.MODEL -> spec.modelPlaceholder
            TtsFieldKind.BASE_URL -> spec.baseUrlPlaceholder
            TtsFieldKind.LANGUAGE -> "id, ja, en, ko, zh, atau auto"
        }
        val helper = when (kind) {
            TtsFieldKind.API_KEY -> spec.apiKeyHelper
            TtsFieldKind.VOICE_ID -> spec.voiceIdHelper
            TtsFieldKind.MODEL -> spec.modelHelper
            TtsFieldKind.BASE_URL -> spec.baseUrlHelper
            TtsFieldKind.LANGUAGE -> "Masukkan kode bahasa ISO-639-1 / BCP-47 (mis. id, ja, en, ko, zh) atau 'auto' untuk campuran."
        }
        RemInputDialog(
            subtitle = "${kind.title} (${spec.displayName})",
            value = ttsFieldInput,
            onValueChange = { ttsFieldInput = it },
            placeholder = placeholder,
            helperText = helper,
            isSecret = kind.isSecret,
            confirmText = "Simpan",
            dismissText = "Batal",
            destructiveActionText = if (kind != TtsFieldKind.LANGUAGE && ttsFieldInput.isNotBlank()) "Hapus" else null,
            onDestructiveAction = if (kind != TtsFieldKind.LANGUAGE && ttsFieldInput.isNotBlank()) {
                {
                    onSaveTtsFieldValue(providerId, kind, "")
                    editingTtsField = null
                }
            } else null,
            onConfirm = {
                onSaveTtsFieldValue(providerId, kind, ttsFieldInput)
                editingTtsField = null
            },
            onDismiss = { editingTtsField = null }
        )
    }

    if (showImportModeDialog) {
        RemAlertDialog(
            title = "Mode Import ZIP v3",
            description = "Pilih 'Merge' untuk menggabungkan data baru tanpa menghapus data lama, atau 'Replace' untuk mengganti seluruh data dengan isi file ZIP.",
            confirmText = "Merge",
            secondaryConfirmText = "Replace",
            dismissText = "Batal",
            tone = RemAlertTone.INFO,
            badgeIcon = Icons.Outlined.Settings,
            onConfirm = {
                importReplaceMode = false
                showImportModeDialog = false
                importZipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
            },
            onSecondaryConfirm = {
                importReplaceMode = true
                showImportModeDialog = false
                importZipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
            },
            onDismiss = { showImportModeDialog = false }
        )
    }

    pendingPinPayload?.let { payload ->
        RemInputDialog(
            subtitle = "PIN Tautan Privat LinkKu",
            value = pinInput,
            onValueChange = { pinInput = it.filter { ch -> ch.isDigit() }.take(8) },
            placeholder = "PIN 4-digit...",
            helperText = "Backup ZIP ini berisi tautan privat LinkKu terenkripsi AES-GCM. Masukkan PIN untuk mendekripsi, atau lewati untuk data publik saja.",
            keyboardType = KeyboardType.NumberPassword,
            maxLength = 8,
            confirmText = "Dekripsi",
            dismissText = "Lewati",
            confirmEnabled = pinInput.isNotBlank(),
            onConfirm = {
                val pin = pinInput
                pendingPinPayload = null
                scope.launch {
                    when (val res = onImportZip(payload.zipBytes, payload.replaceAll, pin)) {
                        is EcosystemZipImportResult.Success -> onShowBanner(res.summary)
                        is EcosystemZipImportResult.Error -> onShowBanner(res.message)
                        is EcosystemZipImportResult.NeedsPin -> onShowBanner("PIN diperlukan")
                    }
                }
            },
            onDismiss = {
                pendingPinPayload = null
                scope.launch {
                    when (val res = onImportZip(payload.zipBytes, payload.replaceAll, "")) {
                        is EcosystemZipImportResult.Success -> onShowBanner("${res.summary} (tanpa link privat)")
                        is EcosystemZipImportResult.Error -> onShowBanner(res.message)
                        is EcosystemZipImportResult.NeedsPin -> Unit
                    }
                }
            }
        )
    }

    pendingResetTarget?.let { target ->
        val isAll = target == "ALL"
        val label = if (isAll) "Seluruh Data Asisten Rem" else "Data $target"
        RemAlertDialog(
            title = "Reset $label?",
            description = if (isAll) {
                "Tindakan ini akan menghapus semua data Daily OS, IdeKu, Kronik, CuciMoney+, LinkKu, serta riwayat obrolan & memori Asisten Rem, $profileName."
            } else {
                "Semua data lokal untuk modul $target akan dikosongkan dan dikembalikan ke kondisi awal, $profileName."
            },
            confirmText = "Ya, Reset",
            dismissText = "Batal",
            tone = RemAlertTone.DANGER,
            onConfirm = {
                when (target) {
                    "Daily OS" -> onResetDailyOs()
                    "IdeKu" -> onResetIdeku()
                    "Kronik" -> onResetKronik()
                    "CuciMoney+" -> onResetCuciMoney()
                    "LinkKu" -> onResetLinkku()
                    "Asisten" -> onResetAssistantData()
                    "ALL" -> onResetAllData()
                }
                pendingResetTarget = null
            },
            onDismiss = { pendingResetTarget = null }
        )
    }

    if (showMemoryProfileDialog) {
        MemoryProfileSummaryDialog(
            memoryProfile = memoryProfile,
            hasSourceFacts = memories.isNotEmpty() || summaries.isNotEmpty(),
            isSynthesizing = isSynthesizingMemoryProfile,
            onRefresh = onRefreshMemoryProfile,
            onSaveSection = onSaveMemoryProfileSection,
            onDeleteSection = onDeleteMemoryProfileSection,
            onClear = {
                onClearMemoryProfile()
                showMemoryProfileDialog = false
            },
            onDismiss = { showMemoryProfileDialog = false }
        )
    }

    if (showMemoryManagerDialog) {
        MemoryManagerDialog(
            memories = memories,
            summaries = summaries,
            onEditMemory = onEditMemory,
            onSetMemoryDeprecated = onSetMemoryDeprecated,
            onDeleteMemory = onDeleteMemory,
            onDeleteSummary = onDeleteSummary,
            onCleanupNoisy = onCleanupNoisyMemories,
            onClearAll = onClearMemories,
            onDismiss = { showMemoryManagerDialog = false }
        )
    }

    if (showCloudBackupDialog) {
        CloudBackupDialog(
            cloudState = cloudState,
            onConnect = {
                scope.launch {
                    when (val authRes = onConnectCloud()) {
                        is CloudAuthResult.Authorized -> onShowBanner("Google Drive berhasil dihubungkan")
                        is CloudAuthResult.NeedsResolution -> cloudAuthLauncher.launch(
                            IntentSenderRequest.Builder(authRes.intentSender).build()
                        )
                        is CloudAuthResult.Failure -> onShowBanner(authRes.message)
                    }
                }
            },
            onDisconnect = onDisconnectCloud,
            onRefreshInfo = { scope.launch { onRefreshCloudInfo() } },
            onBackupNow = {
                scope.launch {
                    val msg = onCloudBackupNow()
                    onShowBanner(msg)
                }
            },
            onPrepareRestore = onPrepareCloudRestore,
            onDecryptBytes = onDecryptCloudBytes,
            onImportPlainZip = { zipBytes, replaceAll ->
                val res = onImportZip(zipBytes, replaceAll, null)
                when (res) {
                    is EcosystemZipImportResult.Success -> {
                        showCloudBackupDialog = false
                        onShowBanner(res.summary)
                    }
                    is EcosystemZipImportResult.NeedsPin -> {
                        pinInput = ""
                        pendingPinPayload = res
                        showCloudBackupDialog = false
                    }
                    is EcosystemZipImportResult.Error -> onShowBanner(res.message)
                }
            },
            onSetAutoSchedule = onSetCloudAutoSchedule,
            onSetPassphrase = onSetCloudPassphrase,
            onShowBanner = onShowBanner,
            onDismiss = { showCloudBackupDialog = false },
            includeCostumesInCloudBackup = includeCostumesInCloudBackup,
            customCostumeCount = customCostumeCount,
            customCostumeBytes = customCostumeBytes,
            onSetIncludeCostumesInCloudBackup = onSetIncludeCostumesInCloudBackup
        )
    }

    if (showManageCostumesDialog) {
        ManageCostumesDialog(
            costumes = availableCostumes,
            activeCostumeId = remCostume,
            describingCostumeId = describingCostumeId,
            onRenameCostume = onRenameCostume,
            onUpdateCostumeDescription = onUpdateCostumeDescription,
            onAnalyzeCostume = onAnalyzeCostume,
            onDeleteCostume = onDeleteCostume,
            onDismiss = { showManageCostumesDialog = false }
        )
    }

    SetelanSkillsDialogsHost(
        skills = skills,
        referencesBySkillId = skillReferencesBySkillId,
        pendingImportCandidate = pendingImportCandidate,
        editingSkillTarget = editingSkillTarget,
        showCreateManualDialog = showCreateManualSkillDialog,
        onDismissImportCandidate = { pendingImportCandidate = null },
        onConfirmImportAsNewSkill = { onImportNewSkillFromCandidate(it) },
        onConfirmImportReferenceToSkill = { skillId, cand -> onImportReferenceFromCandidate(skillId, cand) },
        onDismissCreateManual = { showCreateManualSkillDialog = false },
        onSaveSkill = onSaveManualSkill,
        onDismissEditingSkill = { editingSkillTarget = null },
        onForkSkillToInternal = onForkSkillToInternal,
        onDeleteInternalSkill = onDeleteInternalSkill,
        onSaveReferenceFile = onSaveInternalReference,
        onDeleteReferenceFile = onDeleteInternalReference,
        onPickReferenceForSkill = { skillId ->
            pendingImportTargetSkillId = skillId
            skillMarkdownImportLauncher.launch(arrayOf("text/markdown", "text/plain", "*/*"))
        }
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DominantBg)
            .statusBarsPadding()
    ) {
        val currentPage = activeSubPage
        if (currentPage == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DominantBg.copy(alpha = 0.94f))
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Setelan",
                    fontFamily = EditorialSerif,
                    fontSize = 28.sp,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Preferensi, AI, Memori, & Backup Data",
                    fontFamily = UiSans,
                    fontSize = 12.5.sp,
                    color = TextMuted
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DominantBg.copy(alpha = 0.94f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ElevatedSurface)
                        .border(1.dp, BorderLight, CircleShape)
                        .clickable { activeSubPage = null },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Kembali ke Setelan",
                        tint = TextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentPage.title,
                        fontFamily = EditorialSerif,
                        fontSize = 22.sp,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentPage.subtitle,
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

        key(currentPage) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                when (currentPage) {
                    null -> {
                        // 1. Profil
                        item(key = "hub_profil") {
                            SettingsSection(title = "PROFIL") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(ElevatedSurface)
                                                .border(1.dp, BorderLight, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Person,
                                                contentDescription = null,
                                                tint = TextPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = profileName,
                                                fontFamily = UiSans,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = "Profil Lokal • Tanpa Cloud Sync",
                                                fontFamily = UiSans,
                                                fontSize = 11.5.sp,
                                                color = TextMuted
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                profileInput = profileName
                                                showProfileDialog = true
                                            }
                                    ) {
                                        NestedPill {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = null,
                                                tint = TextMuted,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text("Ubah", fontFamily = UiSans, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                                        }
                                    }
                                }
                            }
                        }

                        // 1A. Kategori Pengaturan Lanjutan (Hub -> Sub-Halaman)
                        item(key = "hub_pengaturan_lanjutan") {
                            val aiBadgeText = when {
                                isTestingApi -> "Menguji"
                                apiConnectionOk -> "Siap"
                                else -> "Belum diatur"
                            }
                            val aiBadgeColor = when {
                                isTestingApi -> SemanticWarning
                                apiConnectionOk -> SemanticSuccess
                                else -> SemanticWarning
                            }
                            val notifActive = hasNotifPerm && (notifHabitEnabled || notifTodoEnabled || proactiveNotifEnabled)
                            val notifSummary = buildString {
                                append(if (notifHabitEnabled || notifTodoEnabled) "Daily OS" else "Jadwal mati")
                                append(" • ")
                                append(if (proactiveNotifEnabled) "Proaktif aktif" else "Proaktif mati")
                                append(" • ")
                                append(if (hasCalPerm) "Kalender OK" else "Kalender off")
                            }
                            val backupSummary = if (cloudState.connected) {
                                "ZIP: $lastBackupLabel • Drive: ${cloudState.lastBackupLabel}"
                            } else {
                                "Backup: $lastBackupLabel • Cloud belum terhubung"
                            }

                            SettingsSection(title = "PENGATURAN LANJUTAN", trailing = "Pilih kategori") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SetelanNavRow(
                                        icon = Icons.Outlined.Settings,
                                        iconTint = AccentBlue,
                                        title = "AI & Suara",
                                        summary = "${aiConfig.displayFor(AiConfigField.LLM_MODEL)} • ${ttsEngineMode.label} • ${toolCallMode.label}",
                                        badgeText = aiBadgeText,
                                        badgeColor = aiBadgeColor,
                                        onClick = { activeSubPage = SetelanSubPage.AI_SUARA }
                                    )
                                    val scheduleActiveCount = listOf(
                                        stageSchedule.wallpaperScheduleEnabled,
                                        stageSchedule.costumeScheduleEnabled,
                                        stageSchedule.particleScheduleEnabled
                                    ).count { it }
                                    val particleLabel = com.ecosystemku.assistant.live2d.StageParticleEffect
                                        .fromIdOrDefault(stageParticleEffect).label
                                    val panggungSummary = buildList {
                                        add(if (scheduleActiveCount > 0) "Jadwal $scheduleActiveCount aktif" else "Jadwal mati")
                                        add(if (stageSchedule.particleScheduleEnabled) "Partikel otomatis" else "Partikel: $particleLabel")
                                        add(if (ambientState.isPlaying) "${ambientState.activeChannelCount} suara aktif" else "Suara mati")
                                    }.joinToString(" • ")
                                    val panggungActive = scheduleActiveCount > 0 ||
                                        stageParticleEffect != com.ecosystemku.assistant.live2d.StageParticleEffect.NONE.id ||
                                        ambientState.isPlaying
                                    SetelanNavRow(
                                        icon = Icons.Outlined.GraphicEq,
                                        iconTint = AccentBlue,
                                        title = "Panggung & Suasana",
                                        summary = panggungSummary,
                                        badgeText = if (panggungActive) "Aktif" else null,
                                        onClick = { activeSubPage = SetelanSubPage.PANGGUNG_SUASANA }
                                    )
                                    val totalRefFiles = skills.sumOf { it.refFileCount }
                                    val activeSkillsCount = skills.count { it.enabled }
                                    SetelanNavRow(
                                        icon = Icons.Outlined.AutoAwesome,
                                        iconTint = AccentBlue,
                                        title = "Keahlian & Referensi",
                                        summary = "$activeSkillsCount/${skills.size} skill aktif • $totalRefFiles file referensi" +
                                            (linkedSkillFolderName?.let { " • Folder: $it" } ?: ""),
                                        badgeText = if (skillsEnabled) "Aktif" else null,
                                        onClick = { activeSubPage = SetelanSubPage.KEAHLIAN_REFERENSI }
                                    )
                                    SetelanNavRow(
                                        icon = Icons.Outlined.Psychology,
                                        iconTint = AppIdeKu,
                                        title = "Memori & Otak Digital",
                                        summary = "${memories.size} fakta • $kgNodeCount simpul KG • ${if (autoLearnMemory) "Auto-learn aktif" else "Manual"}",
                                        badgeText = if (autoLearnMemory) "Aktif" else null,
                                        onClick = { activeSubPage = SetelanSubPage.MEMORI_KG }
                                    )
                                    SetelanNavRow(
                                        icon = Icons.Outlined.Notifications,
                                        iconTint = AppDailyOs,
                                        title = "Notifikasi & Izin",
                                        summary = notifSummary,
                                        badgeText = if (notifActive) "Aktif" else null,
                                        onClick = { activeSubPage = SetelanSubPage.NOTIFIKASI_IZIN }
                                    )
                                    SetelanNavRow(
                                        icon = Icons.Outlined.CloudUpload,
                                        iconTint = AppCuciMoney,
                                        title = "Backup & Data",
                                        summary = backupSummary,
                                        badgeText = if (cloudState.connected) "Drive" else null,
                                        onClick = { activeSubPage = SetelanSubPage.BACKUP_DATA }
                                    )
                                }
                            }
                        }

                        // 5. Tampilan (Mode Warna Sistem / Terang / Gelap, Kostum Live2D, Wallpaper Stage)
                        item(key = "hub_tampilan") {
                            SettingsSection(title = "TAMPILAN") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Mode Warna", fontFamily = UiSans, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                                        Text("Skala teks mengikuti sistem", fontFamily = UiSans, fontSize = 11.sp, color = TextMuted)
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(ElevatedSurface)
                                            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                                            .padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val isSys = themeMode == "system"
                                        val isLight = themeMode == "light"
                                        val isDark = themeMode != "system" && themeMode != "light"

                                        SegmentedPillButton(
                                            label = "Sistem",
                                            active = isSys,
                                            onClick = { onSetThemeMode("system") }
                                        )
                                        SegmentedPillButton(
                                            label = "Terang",
                                            active = isLight,
                                            onClick = { onSetThemeMode("light") }
                                        )
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(if (isDark) AccentBlue else Color.Transparent)
                                                .clickable { onSetThemeMode("dark") }
                                                .padding(vertical = 7.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DarkMode,
                                                contentDescription = null,
                                                tint = if (isDark) DominantBg else TextMuted,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = "Gelap",
                                                fontFamily = UiSans,
                                                fontSize = 12.sp,
                                                fontWeight = if (isDark) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (isDark) DominantBg else TextMuted
                                            )
                                        }
                                    }

                                    HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                                    CostumeSelectorSection(
                                        activeCostumeId = remCostume,
                                        costumes = availableCostumes,
                                        isImporting = isImportingCostume,
                                        onSelectCostume = onSetRemCostume,
                                        onImportClick = {
                                            costumeZipLauncher.launch(
                                                arrayOf(
                                                    "application/zip",
                                                    "application/x-zip-compressed",
                                                    "application/octet-stream"
                                                )
                                            )
                                        },
                                        onOpenManage = { showManageCostumesDialog = true }
                                    )

                                    HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                                    val previewBmp = remember(stageWallpaperFile) {
                                        stageWallpaperFile?.let { name ->
                                            val file = File(File(context.filesDir, "stage_wallpaper"), name)
                                            if (file.exists()) {
                                                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                                                BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
                                            } else null
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(ElevatedSurface)
                                                    .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (previewBmp != null) {
                                                    Image(
                                                        bitmap = previewBmp,
                                                        contentDescription = "Preview Wallpaper Rem",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Image,
                                                        contentDescription = null,
                                                        tint = AccentBlue,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Column {
                                                Text(
                                                    text = "Wallpaper Asisten Rem",
                                                    fontFamily = UiSans,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = TextPrimary
                                                )
                                                Text(
                                                    text = if (stageWallpaperFile != null) "Gambar kustom aktif" else "Default (Aura Biru)",
                                                    fontFamily = UiSans,
                                                    fontSize = 11.sp,
                                                    color = TextMuted
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { wallpaperPickerLauncher.launch("image/*") }
                                        ) {
                                            NestedPill {
                                                Icon(
                                                    imageVector = Icons.Outlined.Image,
                                                    contentDescription = null,
                                                    tint = AccentBlue,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = if (stageWallpaperFile != null) "Ganti Gambar" else "Pilih Gambar",
                                                    fontFamily = UiSans,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = TextPrimary
                                                )
                                            }
                                        }

                                        if (stageWallpaperFile != null) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { onResetStageWallpaper() }
                                            ) {
                                                NestedPill {
                                                    Icon(
                                                        imageVector = Icons.Outlined.RestartAlt,
                                                        contentDescription = null,
                                                        tint = SemanticDanger,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = "Reset",
                                                        fontFamily = UiSans,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = SemanticDanger
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (stageWallpaperFile != null || stageSchedule.wallpaperScheduleEnabled) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "Redupkan Background",
                                                    fontFamily = UiSans,
                                                    fontSize = 12.sp,
                                                    color = TextMuted
                                                )
                                                Text(
                                                    text = "${(stageWallpaperDim * 100).roundToInt()}%",
                                                    fontFamily = UiSans,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = AccentBlue
                                                )
                                            }
                                            Slider(
                                                value = stageWallpaperDim.coerceIn(0f, 0.8f),
                                                onValueChange = { onChangeStageWallpaperDim(it) },
                                                valueRange = 0f..0.8f,
                                                colors = SliderDefaults.colors(
                                                    thumbColor = AccentBlue,
                                                    activeTrackColor = AccentBlue,
                                                    inactiveTrackColor = ElevatedSurface
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 7. Tentang
                        item(key = "hub_tentang") {
                            SettingsSection(title = "TENTANG") {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "Asisten Rem v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                                fontFamily = UiSans,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextPrimary
                                            )
                                            Text("Android Native Super App • Kotlin Compose", fontFamily = UiSans, fontSize = 11.sp, color = TextMuted)
                                        }
                                        NestedPill {
                                            Text("v${BuildConfig.VERSION_NAME}", fontFamily = UiSans, fontSize = 10.5.sp, color = TextMuted)
                                        }
                                    }

                                    HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            NestedPill { Text("Live2D Cubism", fontFamily = UiSans, fontSize = 10.5.sp, color = TextMuted) }
                                            NestedPill { Text("OFL Fonts", fontFamily = UiSans, fontSize = 10.5.sp, color = TextMuted) }
                                        }
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    runCatching {
                                                        uriHandler.openUri("https://github.com/wisnuwrdh/Rem-assistant")
                                                    }
                                                }
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text("Repositori GitHub", fontFamily = UiSans, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = AccentBlue)
                                            Icon(Icons.Outlined.NorthEast, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SetelanSubPage.KEAHLIAN_REFERENSI -> {
                        setelanSkillsItems(
                            skillsEnabled = skillsEnabled,
                            skills = skills,
                            linkedFolderName = linkedSkillFolderName,
                            lastSyncLabel = lastSkillSyncLabel,
                            isSyncingSkills = isSyncingSkills,
                            onToggleSkillsEnabled = onToggleSkillsEnabled,
                            onPickFolder = { skillFolderLauncher.launch(null) },
                            onSyncNow = onSyncSkillsNow,
                            onUnlinkFolder = onUnlinkSkillFolder,
                            onStartSkillCreatorWithRem = {
                                activeSubPage = null
                                onStartSkillCreator()
                            },
                            onOpenCreateManual = { showCreateManualSkillDialog = true },
                            onOpenImportMarkdown = {
                                pendingImportTargetSkillId = null
                                skillMarkdownImportLauncher.launch(arrayOf("text/markdown", "text/plain", "*/*"))
                            },
                            onToggleSingleSkill = onToggleSingleSkill,
                            onOpenSkillDetail = { editingSkillTarget = it }
                        )
                    }

                    SetelanSubPage.MEMORI_KG -> {
                        setelanMemoriKgItems(
                            profileName = profileName,
                            memories = memories,
                            summaries = summaries,
                            memoryProfile = memoryProfile,
                            isSynthesizingMemoryProfile = isSynthesizingMemoryProfile,
                            autoLearnMemory = autoLearnMemory,
                            isLearningMemory = isLearningMemory,
                            kgNodeCount = kgNodeCount,
                            kgEdgeCount = kgEdgeCount,
                            kgMicroQuestionsEnabled = kgMicroQuestionsEnabled,
                            skillsEnabled = skillsEnabled,
                            kgWeeklyReflectionEnabled = kgWeeklyReflectionEnabled,
                            kgWeeklyReflectionDay = kgWeeklyReflectionDay,
                            kgWeeklyReflectionTime = kgWeeklyReflectionTime,
                            onToggleAutoLearn = onToggleAutoLearn,
                            onOpenMemoryProfile = {
                                showMemoryProfileDialog = true
                                if (memoryProfile.sections.isEmpty() && (memories.isNotEmpty() || summaries.isNotEmpty())) {
                                    onRefreshMemoryProfile()
                                }
                            },
                            onOpenKnowledgeGraph = onOpenKnowledgeGraph,
                            onToggleKgMicroQuestions = onToggleKgMicroQuestions,
                            onToggleSkillsEnabled = onToggleSkillsEnabled,
                            onToggleKgWeeklyReflection = onToggleKgWeeklyReflection,
                            onSetKgWeeklyReflectionSchedule = onSetKgWeeklyReflectionSchedule,
                            onPickTime = { current, subtitle, onPicked ->
                                pickTime(current = current, subtitle = subtitle, onPicked = onPicked)
                            },
                            onAddManualMemory = onAddManualMemory,
                            onOpenMemoryManager = { showMemoryManagerDialog = true }
                        )
                    }

                    SetelanSubPage.AI_SUARA -> {
                        setelanAiSuaraItems(
                            aiConfig = aiConfig,
                            toolCallMode = toolCallMode,
                            maxTokensPreset = maxTokensPreset,
                            customStyleInstructions = customStyleInstructions,
                            ttsEngineMode = ttsEngineMode,
                            inspectedTtsProvider = inspectedTtsProvider,
                            isTestingTts = isTestingTts,
                            ttsStatusMessage = ttsStatusMessage,
                            ttsStatusOk = ttsStatusOk,
                            localPiperStatus = localPiperStatus,
                            isImportingLocalPiper = isImportingLocalPiper,
                            localPiperError = localPiperError,
                            localPiperTestMessage = localPiperTestMessage,
                            localPiperTestStatusOk = localPiperTestStatusOk,
                            isTestingApi = isTestingApi,
                            apiConnectionOk = apiConnectionOk,
                            apiConnectionLabel = apiConnectionLabel,
                            callBackgroundEnabled = callBackgroundEnabled,
                            callTwsMicMode = callTwsMicMode,
                            callSttMode = callSttMode,
                            onEditAiField = { field ->
                                aiFieldInput = onGetAiConfigValue(field)
                                editingAiField = field
                            },
                            onSetToolCallMode = onSetToolCallMode,
                            onSetMaxTokensPreset = onSetMaxTokensPreset,
                            onEditCustomStyleInstructions = {
                                customStyleInput = customStyleInstructions
                                showCustomStyleDialog = true
                            },
                            onSelectLlmProfile = onSelectLlmProfile,
                            onSetTtsEngineMode = onSetTtsEngineMode,
                            onSelectInspectedTtsProvider = onSelectInspectedTtsProvider,
                            onEditTtsField = { providerId, kind ->
                                ttsFieldInput = onGetTtsFieldValue(providerId, kind)
                                editingTtsField = providerId to kind
                            },
                            onEditTtsLanguage = { providerId, langCode ->
                                ttsFieldInput = langCode
                                editingTtsField = providerId to TtsFieldKind.LANGUAGE
                            },
                            onSaveTtsFieldValue = onSaveTtsFieldValue,
                            onTestCloudTtsVoice = onTestCloudTtsVoice,
                            onLaunchLocalPiperZip = {
                                localPiperZipLauncher.launch(
                                    arrayOf("application/zip", "application/x-zip-compressed", "*/*")
                                )
                            },
                            onTestLocalPiperVoice = onTestLocalPiperVoice,
                            onTestLocalPiperBilingualVoice = onTestLocalPiperBilingualVoice,
                            onRequestDeleteLocalPiper = { showDeleteLocalPiperConfirm = true },
                            onTestApiConnection = onTestApiConnection,
                            onToggleCallBackground = { next ->
                                onSetCallBackgroundEnabled(next)
                                if (next) {
                                    ensureNotificationPermission()
                                    if (!hasMicPerm) {
                                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            onSetCallTwsMicMode = onSetCallTwsMicMode,
                            onSetCallSttMode = onSetCallSttMode
                        )
                    }

                    SetelanSubPage.PANGGUNG_SUASANA -> {
                        setelanPanggungSuasanaItems(
                            remCostumeId = remCostume,
                            availableCostumes = availableCostumes,
                            stageWallpaperFile = stageWallpaperFile,
                            stageSchedule = stageSchedule,
                            activeScheduleSlotId = activeScheduleSlotId,
                            stageParticleEffect = stageParticleEffect,
                            stageParticleDensity = stageParticleDensity,
                            ambientState = ambientState,
                            onToggleWallpaperSchedule = onToggleWallpaperSchedule,
                            onToggleCostumeSchedule = onToggleCostumeSchedule,
                            onToggleParticleSchedule = onToggleParticleSchedule,
                            onSetStageScheduleSlotTime = onSetStageScheduleSlotTime,
                            onPickSlotWallpaper = { slotId ->
                                pendingWallpaperSlotId = slotId
                                slotWallpaperPickerLauncher.launch("image/*")
                            },
                            onClearSlotWallpaper = onClearStageScheduleSlotWallpaper,
                            onSetStageScheduleSlotCostume = onSetStageScheduleSlotCostume,
                            onSetStageScheduleSlotParticle = onSetStageScheduleSlotParticle,
                            onSetStageParticleEffect = onSetStageParticleEffect,
                            onSetStageParticleDensity = onSetStageParticleDensity,
                            onToggleAmbientPlaying = onToggleAmbientPlaying,
                            onOpenAmbientMixer = { showAmbientMixerSheet = true }
                        )
                    }

                    SetelanSubPage.BACKUP_DATA -> {
                        setelanBackupDataItems(
                            lastBackupLabel = lastBackupLabel,
                            cloudState = cloudState,
                            includeCostumesInManualBackup = includeCostumesInManualBackup,
                            customCostumeCount = customCostumeCount,
                            customCostumeBytes = customCostumeBytes,
                            onSetIncludeCostumesInManualBackup = onSetIncludeCostumesInManualBackup,
                            onExportZipClick = {
                                exportZipLauncher.launch("asisten_rem_backup_${LocalDate.now()}.zip")
                            },
                            onOpenImportDialog = { showImportModeDialog = true },
                            onOpenCloudBackup = { showCloudBackupDialog = true },
                            onRequestResetTarget = { target -> pendingResetTarget = target }
                        )
                    }

                    SetelanSubPage.NOTIFIKASI_IZIN -> {
                        setelanNotifIzinItems(
                            profileName = profileName,
                            hasNotifPerm = hasNotifPerm,
                            notifHabitEnabled = notifHabitEnabled,
                            notifTodoEnabled = notifTodoEnabled,
                            notifHabitTime = notifHabitTime,
                            notifTodoTime = notifTodoTime,
                            proactiveNotifEnabled = proactiveNotifEnabled,
                            proactiveFinanceEnabled = proactiveFinanceEnabled,
                            proactiveHabitsEnabled = proactiveHabitsEnabled,
                            proactiveReflectionEnabled = proactiveReflectionEnabled,
                            proactiveIdeasEnabled = proactiveIdeasEnabled,
                            proactiveCalendarEnabled = proactiveCalendarEnabled,
                            proactiveQuietStart = proactiveQuietStart,
                            proactiveQuietEnd = proactiveQuietEnd,
                            hasCalPerm = hasCalPerm,
                            deviceLocationOptIn = deviceLocationOptIn,
                            hasLocPerm = hasLocPerm,
                            isDefaultAssist = isDefaultAssist,
                            twsAssistDirectCallEnabled = twsAssistDirectCallEnabled,
                            hasMicPerm = hasMicPerm,
                            hasBatteryIgnoreOptIn = hasBatteryIgnore,
                            onPickTime = { current, subtitle, onPicked ->
                                pickTime(current = current, subtitle = subtitle, onPicked = onPicked)
                            },
                            onSetNotifTimes = onSetNotifTimes,
                            onToggleNotifHabit = { next ->
                                if (next) ensureNotificationPermission()
                                onSetNotifHabitEnabled(next)
                            },
                            onToggleNotifTodo = { next ->
                                if (next) ensureNotificationPermission()
                                onSetNotifTodoEnabled(next)
                            },
                            onToggleProactiveNotif = { next ->
                                if (next) ensureNotificationPermission()
                                onSetProactiveNotifEnabled(next)
                            },
                            onSetProactiveCategoryEnabled = onSetProactiveCategoryEnabled,
                            onSetProactiveQuietHours = onSetProactiveQuietHours,
                            onCheckProactiveClick = {
                                hasNotifPerm = DailyOsNotificationHelper.hasNotificationPermission(context)
                                if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onTestProactiveCheck()
                                }
                            },
                            onTestNotificationClick = {
                                hasNotifPerm = DailyOsNotificationHelper.hasNotificationPermission(context)
                                if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    pendingTestAfterPerm = true
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onTestNotification()
                                }
                            },
                            onRequestCalPermission = {
                                calPermLauncher.launch(Manifest.permission.READ_CALENDAR)
                            },
                            onToggleDeviceLocation = {
                                val locOn = deviceLocationOptIn && hasLocPerm
                                if (locOn) {
                                    onSetDeviceLocationOptIn(false)
                                } else {
                                    hasLocPerm = AndroidDeviceBridge.hasLocationPermission(context)
                                    if (hasLocPerm) {
                                        onSetDeviceLocationOptIn(true)
                                    } else {
                                        locPermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                    }
                                }
                            },
                            onRequestAssistRole = {
                                val roleIntent = AndroidDeviceBridge.createRequestAssistantRoleIntent(context)
                                if (roleIntent != null) {
                                    runCatching { assistRoleLauncher.launch(roleIntent) }
                                        .onFailure { AndroidDeviceBridge.openSystemSettings(context, "assistant") }
                                } else {
                                    AndroidDeviceBridge.openSystemSettings(context, "assistant")
                                }
                            },
                            onToggleTwsAssistDirectCall = { next ->
                                onSetTwsAssistDirectCallEnabled(next)
                                if (next && !hasMicPerm) {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onRequestMicPermission = {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onRequestBatteryIgnore = {
                                runCatching {
                                    batteryOptLauncher.launch(
                                        AndroidDeviceBridge.createIgnoreBatteryOptimizationsIntent(context)
                                    )
                                }.onFailure {
                                    AndroidDeviceBridge.openSystemSettings(context, "baterai")
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAmbientMixerSheet) {
        AmbientMixerSheet(
            state = ambientState,
            onDismiss = { showAmbientMixerSheet = false },
            onTogglePlaying = onToggleAmbientPlaying,
            onChangeChannelVolume = onSetAmbientChannelVolume,
            onApplyPreset = onApplyAmbientPreset,
            onSaveCustomMix = onSaveCustomAmbientMix,
            onDeleteCustomMix = onDeleteCustomAmbientMix,
            onSetTimerMinutes = onSetAmbientTimerMinutes,
            onResetVolumes = onResetAmbientVolumes,
            onImportCustomMusic = onImportCustomAmbientMusic,
            onClearCustomMusic = onClearCustomAmbientMusic
        )
    }
}

@Composable
private fun RowScope.SegmentedPillButton(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) AccentBlue else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = UiSans,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) DominantBg else TextMuted
        )
    }
}
