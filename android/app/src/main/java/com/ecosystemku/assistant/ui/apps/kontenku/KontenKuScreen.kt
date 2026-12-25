package com.ecosystemku.assistant.ui.apps.kontenku

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ecosystemku.assistant.data.local.ContentHookEntity
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.local.ContentProfileEntity
import com.ecosystemku.assistant.data.network.HookVariationOption
import com.ecosystemku.assistant.data.network.PlannedScheduleSuggestion
import com.ecosystemku.assistant.data.network.RepurposeDraftResult
import com.ecosystemku.assistant.ui.components.LocalRemToast
import com.ecosystemku.assistant.ui.theme.AppKontenKu
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.EditorialSerif
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.UiSans
import java.time.LocalDate
import kotlinx.coroutines.launch

private enum class VoiceCaptureTarget { DRAFT, HOOK }

@Composable
fun KontenKuScreen(
    uiState: KontenKuUiState,
    actions: KontenKuActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    profileName: String = "Tuan",
    voiceAutoSendEnabled: Boolean = false,
    onToggleVoiceAutoSend: (Boolean) -> Unit = {},
    onGenerateHookVariations: suspend (ContentItemEntity) -> Result<List<HookVariationOption>> = {
        Result.failure(IllegalStateException("AI tidak tersedia"))
    },
    onRepurposeContent: suspend (ContentItemEntity, String, String) -> Result<RepurposeDraftResult> = { _, _, _ ->
        Result.failure(IllegalStateException("AI tidak tersedia"))
    },
    onPlanWeeklySchedule: suspend (List<ContentItemEntity>, String) -> Result<List<PlannedScheduleSuggestion>> = { _, _ ->
        Result.failure(IllegalStateException("AI tidak tersedia"))
    },
    onSuggestPillars: suspend (String) -> Result<List<String>> = {
        Result.failure(IllegalStateException("AI tidak tersedia"))
    },
    onOpenStressTest: (com.ecosystemku.assistant.ui.components.StressPreviewMode, com.ecosystemku.assistant.domain.stresstest.StressTestScenario) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val remToast = LocalRemToast.current

    var activeTab by remember { mutableStateOf(KontenKuTab.DAPUR) }

    // Dapur filter state
    var stageFilter by remember { mutableStateOf<ContentStage?>(null) }
    var funnelFilter by remember { mutableStateOf<ContentFunnel?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    // Jadwal week state
    var weekStartDate by remember { mutableStateOf(KontenKuHelpers.currentWeekStartDate()) }

    // Profil Hook filter
    var hookPatternFilter by remember { mutableStateOf<HookPattern?>(null) }

    // Modals & sheets state
    var showItemEditor by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ContentItemEntity?>(null) }
    var editorPresetDate by remember { mutableStateOf("") }
    var deleteItemTarget by remember { mutableStateOf<ContentItemEntity?>(null) }

    // Hook Variations AI modal
    var hookVarTarget by remember { mutableStateOf<ContentItemEntity?>(null) }
    var hookVarLoading by remember { mutableStateOf(false) }
    var hookVarOptions by remember { mutableStateOf<List<HookVariationOption>>(emptyList()) }
    var hookVarError by remember { mutableStateOf<String?>(null) }

    // Repurpose AI modal
    var repurposeTarget by remember { mutableStateOf<ContentItemEntity?>(null) }

    // AI Schedule Planner modal
    var showSchedulePlanner by remember { mutableStateOf(false) }
    var schedulePlanLoading by remember { mutableStateOf(false) }
    var scheduleSuggestions by remember { mutableStateOf<List<PlannedScheduleSuggestion>>(emptyList()) }
    var schedulePlanError by remember { mutableStateOf<String?>(null) }

    // Date pickers & day assignment
    var datePickerTargetItem by remember { mutableStateOf<ContentItemEntity?>(null) }
    var pickForDayTarget by remember { mutableStateOf<String?>(null) }

    // Profile & Notes modals
    var showBrandIqEditor by remember { mutableStateOf(false) }
    var showPersonaEditor by remember { mutableStateOf(false) }
    var editingPersona by remember { mutableStateOf<ContentPersonaDto?>(null) }
    var showCtaEditor by remember { mutableStateOf(false) }
    var editingCta by remember { mutableStateOf<ContentCtaTemplateDto?>(null) }
    var showHookEditor by remember { mutableStateOf(false) }
    var editingHook by remember { mutableStateOf<ContentHookEntity?>(null) }
    var presetHookText by remember { mutableStateOf("") }
    var deleteHookTarget by remember { mutableStateOf<ContentHookEntity?>(null) }
    var learningEditorTarget by remember { mutableStateOf<ContentItemEntity?>(null) }
    var showReviewEditor by remember { mutableStateOf(false) }

    // Voice capture state
    var showVoiceDialog by remember { mutableStateOf(false) }
    var voiceTarget by remember { mutableStateOf(VoiceCaptureTarget.DRAFT) }

    fun handleSpokenText(rawText: String) {
        val clean = rawText.trim()
        if (clean.isEmpty()) return
        when (voiceTarget) {
            VoiceCaptureTarget.DRAFT -> {
                editingItem = ContentItemEntity(
                    title = clean.take(60),
                    body = clean,
                    status = ContentStage.IDEA.key,
                    origin = "voice"
                )
                editorPresetDate = ""
                showItemEditor = true
            }
            VoiceCaptureTarget.HOOK -> {
                editingHook = null
                presetHookText = clean
                showHookEditor = true
            }
        }
    }

    val systemVoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val spoken = res.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (!spoken.isNullOrBlank()) {
            handleSpokenText(spoken)
        }
    }

    fun launchSystemSpeechFallback() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Ceritakan ide konten atau hookmu...")
        }
        runCatching { systemVoiceLauncher.launch(intent) }
            .onFailure { remToast?.warning("Pengenalan suara tidak tersedia di perangkat ini") }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                showVoiceDialog = true
            } else {
                launchSystemSpeechFallback()
            }
        } else {
            remToast?.warning("Izin mikrofon diperlukan untuk Rekam Ide Suara")
        }
    }

    fun startVoiceCapture(target: VoiceCaptureTarget) {
        voiceTarget = target
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                showVoiceDialog = true
            } else {
                launchSystemSpeechFallback()
            }
        } else {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun triggerHookVariations(item: ContentItemEntity) {
        hookVarTarget = item
        hookVarLoading = true
        hookVarOptions = emptyList()
        hookVarError = null
        scope.launch {
            val res = onGenerateHookVariations(item)
            hookVarLoading = false
            res.onSuccess { hookVarOptions = it }
                .onFailure { hookVarError = it.message ?: "Gagal membuat variasi pembuka." }
        }
    }

    fun triggerSchedulePlanner(unscheduled: List<ContentItemEntity>) {
        if (unscheduled.isEmpty()) {
            remToast?.warning("Semua draf sudah terjadwal atau belum ada draf baru")
            return
        }
        showSchedulePlanner = true
        schedulePlanLoading = true
        scheduleSuggestions = emptyList()
        schedulePlanError = null
        scope.launch {
            val res = onPlanWeeklySchedule(unscheduled, weekStartDate)
            schedulePlanLoading = false
            res.onSuccess { scheduleSuggestions = it }
                .onFailure { schedulePlanError = it.message ?: "Gagal menyusun rencana jadwal." }
        }
    }

    BackHandler {
        when {
            showVoiceDialog -> showVoiceDialog = false
            showItemEditor -> { showItemEditor = false; editingItem = null }
            hookVarTarget != null -> hookVarTarget = null
            repurposeTarget != null -> repurposeTarget = null
            showSchedulePlanner -> showSchedulePlanner = false
            datePickerTargetItem != null -> datePickerTargetItem = null
            pickForDayTarget != null -> pickForDayTarget = null
            showBrandIqEditor -> showBrandIqEditor = false
            showPersonaEditor -> { showPersonaEditor = false; editingPersona = null }
            showCtaEditor -> { showCtaEditor = false; editingCta = null }
            showHookEditor -> { showHookEditor = false; editingHook = null; presetHookText = "" }
            learningEditorTarget != null -> learningEditorTarget = null
            showReviewEditor -> showReviewEditor = false
            deleteItemTarget != null -> deleteItemTarget = null
            deleteHookTarget != null -> deleteHookTarget = null
            else -> onClose()
        }
    }

    val profile = uiState.profile
    val pillars = remember(profile.pillarsJson) { KontenKuHelpers.decodePillars(profile.pillarsJson) }
    val personas = remember(profile.personasJson) { KontenKuHelpers.decodePersonas(profile.personasJson) }
    val ctas = remember(profile.ctaTemplatesJson) { KontenKuHelpers.decodeCtas(profile.ctaTemplatesJson) }
    val reviews = remember(profile.reviewsJson) { KontenKuHelpers.decodeReviews(profile.reviewsJson) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DominantBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar
            KontenKuTopBar(
                onClose = onClose,
                onOpenRem = { actions.onStartHandoff(null, false) },
                onAddNew = {
                    editingItem = null
                    editorPresetDate = ""
                    showItemEditor = true
                }
            )
            KontenKuTabStrip(
                activeTab = activeTab,
                onSelectTab = { activeTab = it }
            )
            HorizontalDivider(color = BorderSubtle)

            KontenKuTabHost(
                activeTab = activeTab, uiState = uiState, actions = actions,
                profile = profile, pillars = pillars, personas = personas, ctas = ctas, reviews = reviews,
                stageFilter = stageFilter, funnelFilter = funnelFilter, searchQuery = searchQuery,
                weekStartDate = weekStartDate, hookPatternFilter = hookPatternFilter,
                onStageFilterChange = { stageFilter = it }, onFunnelFilterChange = { funnelFilter = it },
                onSearchChange = { searchQuery = it }, onHookPatternFilterChange = { hookPatternFilter = it },
                onStartVoice = ::startVoiceCapture,
                onAddNew = { editingItem = null; editorPresetDate = ""; showItemEditor = true },
                onOpenItem = { item -> editingItem = item; editorPresetDate = ""; showItemEditor = true },
                onHookVariations = ::triggerHookVariations, onRepurpose = { repurposeTarget = it },
                onDeleteItem = { deleteItemTarget = it },
                onShiftWeek = { d ->
                    val cur = runCatching { LocalDate.parse(weekStartDate) }.getOrDefault(LocalDate.now())
                    weekStartDate = cur.plusWeeks(d.toLong()).toString()
                },
                onResetWeek = { weekStartDate = KontenKuHelpers.currentWeekStartDate() },
                onPlanWithAi = ::triggerSchedulePlanner,
                onOpenDayPicker = { pickForDayTarget = it }, onEditItemDate = { datePickerTargetItem = it },
                onOpenStressTest = onOpenStressTest,
                onEditBrandIq = { showBrandIqEditor = true },
                onAddPersona = { editingPersona = null; showPersonaEditor = true },
                onEditPersona = { p -> editingPersona = p; showPersonaEditor = true },
                onAddCta = { editingCta = null; showCtaEditor = true },
                onEditCta = { c -> editingCta = c; showCtaEditor = true },
                onAddHook = { editingHook = null; presetHookText = ""; showHookEditor = true },
                onHookToDraft = { hook ->
                    editingItem = ContentItemEntity(title = hook.hookText.take(60), hook = hook.hookText, body = hook.notes, status = ContentStage.IDEA.key, origin = "hook:${hook.id}")
                    editorPresetDate = ""; showItemEditor = true
                },
                onEditHook = { h -> editingHook = h; presetHookText = ""; showHookEditor = true },
                onDeleteHook = { deleteHookTarget = it }, onEditLearning = { learningEditorTarget = it },
                onAddReview = { showReviewEditor = true }, onToastSuccess = { remToast?.success(it) }
            )
        }
    }

    KontenKuEditorOverlays(
        profile = profile, pillars = pillars, personas = personas, ctas = ctas, hooks = uiState.hooks,
        reviews = reviews, actions = actions, profileName = profileName,
        voiceAutoSendEnabled = voiceAutoSendEnabled, onToggleVoiceAutoSend = onToggleVoiceAutoSend,
        showItemEditor = showItemEditor, editingItem = editingItem, editorPresetDate = editorPresetDate,
        onDismissItemEditor = { showItemEditor = false; editingItem = null; editorPresetDate = "" },
        showBrandIqEditor = showBrandIqEditor, onSuggestPillars = onSuggestPillars,
        onDismissBrandIq = { showBrandIqEditor = false }, showPersonaEditor = showPersonaEditor,
        editingPersona = editingPersona, onDismissPersona = { showPersonaEditor = false; editingPersona = null },
        showCtaEditor = showCtaEditor, editingCta = editingCta,
        onDismissCta = { showCtaEditor = false; editingCta = null }, showHookEditor = showHookEditor,
        editingHook = editingHook, presetHookText = presetHookText,
        onDismissHook = { showHookEditor = false; editingHook = null; presetHookText = "" },
        learningEditorTarget = learningEditorTarget, onDismissLearning = { learningEditorTarget = null },
        showReviewEditor = showReviewEditor, onDismissReview = { showReviewEditor = false },
        deleteItemTarget = deleteItemTarget, onDismissDeleteItem = { deleteItemTarget = null },
        deleteHookTarget = deleteHookTarget, onDismissDeleteHook = { deleteHookTarget = null },
        showVoiceDialog = showVoiceDialog, onDismissVoice = { showVoiceDialog = false },
        onVoiceSpoken = ::handleSpokenText, onFallbackSystemVoice = ::launchSystemSpeechFallback,
        onToastSuccess = { remToast?.success(it) }
    )

    KontenKuAiOverlays(
        uiState = uiState, actions = actions, weekStartDate = weekStartDate, hookVarTarget = hookVarTarget,
        hookVarLoading = hookVarLoading, hookVarOptions = hookVarOptions, hookVarError = hookVarError,
        onRetryHookVariations = ::triggerHookVariations, onDismissHookVar = { hookVarTarget = null },
        repurposeTarget = repurposeTarget, onRepurposeContent = onRepurposeContent,
        onDismissRepurpose = { repurposeTarget = null }, showSchedulePlanner = showSchedulePlanner,
        schedulePlanLoading = schedulePlanLoading, scheduleSuggestions = scheduleSuggestions,
        schedulePlanError = schedulePlanError, onRetrySchedulePlanner = ::triggerSchedulePlanner,
        onDismissSchedulePlanner = { showSchedulePlanner = false }, datePickerTargetItem = datePickerTargetItem,
        onDismissDatePicker = { datePickerTargetItem = null }, pickForDayTarget = pickForDayTarget,
        onDismissPickForDay = { pickForDayTarget = null },
        onCreateNewForDate = { dayPick ->
            pickForDayTarget = null
            editingItem = null
            editorPresetDate = dayPick
            showItemEditor = true
        },
        onToastSuccess = { remToast?.success(it) }
    )
}

@Composable
private fun KontenKuTopBar(
    onClose: () -> Unit,
    onOpenRem: () -> Unit,
    onAddNew: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SecondarySurface)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ElevatedSurface)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Kembali", tint = TextPrimary, modifier = Modifier.size(18.dp))
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AppKontenKu.copy(alpha = 0.16f))
                    .border(1.dp, AppKontenKu.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Campaign, null, tint = AppKontenKu, modifier = Modifier.size(18.dp))
            }
            Column {
                Text("KontenKu", fontFamily = EditorialSerif, color = TextPrimary, fontSize = 18.sp)
                Text("Dapur · Jadwal · Catatan", fontFamily = UiSans, color = TextMuted, fontSize = 11.sp)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(ElevatedSurface)
                    .border(1.dp, BorderLight, RoundedCornerShape(9.dp))
                    .clickable(onClick = onOpenRem)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Outlined.ChatBubbleOutline, null, tint = AppKontenKu, modifier = Modifier.size(14.dp))
                    Text("Rem", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(AppKontenKu)
                    .clickable(onClick = onAddNew),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Add, "Tambah Konten", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun KontenKuTabStrip(
    activeTab: KontenKuTab,
    onSelectTab: (KontenKuTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SecondarySurface)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        KontenKuTab.entries.forEach { tab ->
            val selected = activeTab == tab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) AppKontenKu.copy(alpha = 0.16f) else ElevatedSurface)
                    .border(
                        1.dp,
                        if (selected) AppKontenKu.copy(alpha = 0.55f) else BorderSubtle,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelectTab(tab) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tab.label,
                    fontFamily = UiSans,
                    fontSize = 11.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) AppKontenKu else TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun KontenKuTabHost(
    activeTab: KontenKuTab,
    uiState: KontenKuUiState,
    actions: KontenKuActions,
    profile: ContentProfileEntity,
    pillars: List<String>,
    personas: List<ContentPersonaDto>,
    ctas: List<ContentCtaTemplateDto>,
    reviews: List<ContentReviewEntryDto>,
    stageFilter: ContentStage?,
    funnelFilter: ContentFunnel?,
    searchQuery: String,
    weekStartDate: String,
    hookPatternFilter: HookPattern?,
    onStageFilterChange: (ContentStage?) -> Unit,
    onFunnelFilterChange: (ContentFunnel?) -> Unit,
    onSearchChange: (String) -> Unit,
    onHookPatternFilterChange: (HookPattern?) -> Unit,
    onStartVoice: (VoiceCaptureTarget) -> Unit,
    onAddNew: () -> Unit,
    onOpenItem: (ContentItemEntity) -> Unit,
    onHookVariations: (ContentItemEntity) -> Unit,
    onRepurpose: (ContentItemEntity) -> Unit,
    onDeleteItem: (ContentItemEntity) -> Unit,
    onShiftWeek: (Int) -> Unit,
    onResetWeek: () -> Unit,
    onPlanWithAi: (List<ContentItemEntity>) -> Unit,
    onOpenDayPicker: (String) -> Unit,
    onEditItemDate: (ContentItemEntity) -> Unit,
    onOpenStressTest: (com.ecosystemku.assistant.ui.components.StressPreviewMode, com.ecosystemku.assistant.domain.stresstest.StressTestScenario) -> Unit,
    onEditBrandIq: () -> Unit,
    onAddPersona: () -> Unit,
    onEditPersona: (ContentPersonaDto) -> Unit,
    onAddCta: () -> Unit,
    onEditCta: (ContentCtaTemplateDto) -> Unit,
    onAddHook: () -> Unit,
    onHookToDraft: (ContentHookEntity) -> Unit,
    onEditHook: (ContentHookEntity) -> Unit,
    onDeleteHook: (ContentHookEntity) -> Unit,
    onEditLearning: (ContentItemEntity) -> Unit,
    onAddReview: () -> Unit,
    onToastSuccess: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    when (activeTab) {
        KontenKuTab.DAPUR -> DapurKontenTabContent(
            items = uiState.items,
            stageFilter = stageFilter,
            funnelFilter = funnelFilter,
            searchQuery = searchQuery,
            onStageFilterChange = onStageFilterChange,
            onFunnelFilterChange = onFunnelFilterChange,
            onSearchChange = onSearchChange,
            onRecordVoiceIdea = { onStartVoice(VoiceCaptureTarget.DRAFT) },
            onAddNew = onAddNew,
            onOpenItem = onOpenItem,
            onChangeStage = { item, newStage ->
                scope.launch { actions.onUpdateItemStage(item.id, newStage) }
            },
            onHookVariations = onHookVariations,
            onRepurpose = onRepurpose,
            onHandoffRem = { item -> actions.onStartHandoff(item, false) },
            onDeleteItem = onDeleteItem
        )

        KontenKuTab.JADWAL -> JadwalTabContent(
            items = uiState.items,
            weekStartDate = weekStartDate,
            onShiftWeek = onShiftWeek,
            onResetWeek = onResetWeek,
            onPlanWithAi = onPlanWithAi,
            onOpenDayPicker = onOpenDayPicker,
            onEditItemDate = onEditItemDate,
            onClearItemDate = { item ->
                scope.launch { actions.onUpdateItemSchedule(item.id, "") }
            },
            onSyncToDailyOs = { item ->
                scope.launch { actions.onSyncToDailyOs(item) }
            },
            onOpenItem = onOpenItem,
            onStressTestTarget = {
                onOpenStressTest(
                    com.ecosystemku.assistant.ui.components.StressPreviewMode.KONTEN_TARGET,
                    com.ecosystemku.assistant.domain.stresstest.StressTestScenario(
                        title = "Target Konten Mingguan",
                        targetWeeklyContent = 3
                    )
                )
            }
        )

        KontenKuTab.PROFIL -> ProfilCatatanTabContent(
            uiState = uiState,
            pillars = pillars,
            personas = personas,
            ctas = ctas,
            reviews = reviews,
            hookPatternFilter = hookPatternFilter,
            onHookPatternFilterChange = onHookPatternFilterChange,
            onEditBrandIq = onEditBrandIq,
            onAddPersona = onAddPersona,
            onEditPersona = onEditPersona,
            onDeletePersona = { p ->
                val next = personas.filterNot { it.id == p.id }
                scope.launch {
                    actions.onSaveProfile(profile.copy(personasJson = KontenKuHelpers.encodePersonas(next)))
                    onToastSuccess("Persona dihapus")
                }
            },
            onAddCta = onAddCta,
            onEditCta = onEditCta,
            onDeleteCta = { c ->
                val next = ctas.filterNot { it.id == c.id }
                scope.launch {
                    actions.onSaveProfile(profile.copy(ctaTemplatesJson = KontenKuHelpers.encodeCtas(next)))
                    onToastSuccess("CTA dihapus")
                }
            },
            onAddHook = onAddHook,
            onRecordVoiceHook = { onStartVoice(VoiceCaptureTarget.HOOK) },
            onHookToDraft = onHookToDraft,
            onEditHook = onEditHook,
            onDeleteHook = onDeleteHook,
            onEditLearning = onEditLearning,
            onEvaluateInChat = { item -> actions.onStartHandoff(item, true) },
            onAddReview = onAddReview
        )
    }
}
