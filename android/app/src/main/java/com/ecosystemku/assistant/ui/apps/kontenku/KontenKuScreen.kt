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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ecosystemku.assistant.data.local.ContentHookEntity
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.network.HookVariationOption
import com.ecosystemku.assistant.data.network.PlannedScheduleSuggestion
import com.ecosystemku.assistant.data.network.RepurposeDraftResult
import com.ecosystemku.assistant.ui.asisten.RemVoiceInputDialog
import com.ecosystemku.assistant.ui.components.LocalRemToast
import com.ecosystemku.assistant.ui.components.RemDatePickerDialog
import com.ecosystemku.assistant.ui.theme.AppDailyOs
import com.ecosystemku.assistant.ui.theme.AppKontenKu
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.EditorialSerif
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.SemanticSuccess
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class VoiceCaptureTarget { DRAFT, HOOK }

private val dayHeaderFmt = DateTimeFormatter.ofPattern("EEEE, dd MMM", Locale("in", "ID"))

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
                            .clickable { actions.onStartHandoff(null, false) }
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
                            .clickable {
                                editingItem = null
                                editorPresetDate = ""
                                showItemEditor = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Add, "Tambah Konten", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // 3-Tab Strip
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
                            .clickable { activeTab = tab }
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
            HorizontalDivider(color = BorderSubtle)

            when (activeTab) {
                KontenKuTab.DAPUR -> DapurKontenTabContent(
                    items = uiState.items,
                    stageFilter = stageFilter,
                    funnelFilter = funnelFilter,
                    searchQuery = searchQuery,
                    onStageFilterChange = { stageFilter = it },
                    onFunnelFilterChange = { funnelFilter = it },
                    onSearchChange = { searchQuery = it },
                    onRecordVoiceIdea = { startVoiceCapture(VoiceCaptureTarget.DRAFT) },
                    onAddNew = {
                        editingItem = null
                        editorPresetDate = ""
                        showItemEditor = true
                    },
                    onOpenItem = { item ->
                        editingItem = item
                        editorPresetDate = ""
                        showItemEditor = true
                    },
                    onChangeStage = { item, newStage ->
                        scope.launch { actions.onUpdateItemStage(item.id, newStage) }
                    },
                    onHookVariations = { item -> triggerHookVariations(item) },
                    onRepurpose = { item -> repurposeTarget = item },
                    onHandoffRem = { item -> actions.onStartHandoff(item, false) },
                    onDeleteItem = { item -> deleteItemTarget = item }
                )

                KontenKuTab.JADWAL -> JadwalTabContent(
                    items = uiState.items,
                    weekStartDate = weekStartDate,
                    onShiftWeek = { deltaWeeks ->
                        val cur = runCatching { LocalDate.parse(weekStartDate) }.getOrDefault(LocalDate.now())
                        weekStartDate = cur.plusWeeks(deltaWeeks.toLong()).toString()
                    },
                    onResetWeek = { weekStartDate = KontenKuHelpers.currentWeekStartDate() },
                    onPlanWithAi = { unscheduled -> triggerSchedulePlanner(unscheduled) },
                    onOpenDayPicker = { date -> pickForDayTarget = date },
                    onEditItemDate = { item -> datePickerTargetItem = item },
                    onClearItemDate = { item ->
                        scope.launch { actions.onUpdateItemSchedule(item.id, "") }
                    },
                    onSyncToDailyOs = { item ->
                        scope.launch { actions.onSyncToDailyOs(item) }
                    },
                    onOpenItem = { item ->
                        editingItem = item
                        editorPresetDate = ""
                        showItemEditor = true
                    },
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
                    onHookPatternFilterChange = { hookPatternFilter = it },
                    onEditBrandIq = { showBrandIqEditor = true },
                    onAddPersona = { editingPersona = null; showPersonaEditor = true },
                    onEditPersona = { p -> editingPersona = p; showPersonaEditor = true },
                    onDeletePersona = { p ->
                        val next = personas.filterNot { it.id == p.id }
                        scope.launch {
                            actions.onSaveProfile(profile.copy(personasJson = KontenKuHelpers.encodePersonas(next)))
                            remToast?.success("Persona dihapus")
                        }
                    },
                    onAddCta = { editingCta = null; showCtaEditor = true },
                    onEditCta = { c -> editingCta = c; showCtaEditor = true },
                    onDeleteCta = { c ->
                        val next = ctas.filterNot { it.id == c.id }
                        scope.launch {
                            actions.onSaveProfile(profile.copy(ctaTemplatesJson = KontenKuHelpers.encodeCtas(next)))
                            remToast?.success("CTA dihapus")
                        }
                    },
                    onAddHook = { editingHook = null; presetHookText = ""; showHookEditor = true },
                    onRecordVoiceHook = { startVoiceCapture(VoiceCaptureTarget.HOOK) },
                    onHookToDraft = { hook ->
                        editingItem = ContentItemEntity(
                            title = hook.hookText.take(60),
                            hook = hook.hookText,
                            body = hook.notes,
                            status = ContentStage.IDEA.key,
                            origin = "hook:${hook.id}"
                        )
                        editorPresetDate = ""
                        showItemEditor = true
                    },
                    onEditHook = { h -> editingHook = h; presetHookText = ""; showHookEditor = true },
                    onDeleteHook = { h -> deleteHookTarget = h },
                    onEditLearning = { item -> learningEditorTarget = item },
                    onEvaluateInChat = { item -> actions.onStartHandoff(item, true) },
                    onAddReview = { showReviewEditor = true }
                )
            }
        }
    }

    // ── Modals ───────────────────────────────────────────────────────────────
    if (showItemEditor) {
        KontenKuItemEditorModal(
            initialItem = editingItem,
            presetScheduledDate = editorPresetDate,
            profilePillars = pillars,
            ctaTemplates = ctas,
            hooks = uiState.hooks,
            onDismiss = { showItemEditor = false; editingItem = null; editorPresetDate = "" },
            onSave = { item ->
                showItemEditor = false
                editingItem = null
                editorPresetDate = ""
                scope.launch {
                    actions.onSaveItem(item)
                    remToast?.success("Draf konten tersimpan")
                }
            }
        )
    }

    val activeHookVarTarget = hookVarTarget
    if (activeHookVarTarget != null) {
        KontenKuHookVariationsModal(
            item = activeHookVarTarget,
            isLoading = hookVarLoading,
            options = hookVarOptions,
            errorText = hookVarError,
            onRetry = { triggerHookVariations(activeHookVarTarget) },
            onApplyHook = { newHook ->
                hookVarTarget = null
                scope.launch {
                    actions.onSaveItem(activeHookVarTarget.copy(hook = newHook))
                    remToast?.success("Pembuka diterapkan ke draf")
                }
            },
            onSaveToBankHook = { opt ->
                scope.launch {
                    actions.onSaveHook(
                        ContentHookEntity(
                            patternType = opt.pattern,
                            hookText = opt.hookText,
                            notes = opt.angleNote
                        )
                    )
                    remToast?.success("Tersimpan ke Bank Hook")
                }
            },
            onDismiss = { hookVarTarget = null }
        )
    }

    val activeRepurposeTarget = repurposeTarget
    if (activeRepurposeTarget != null) {
        KontenKuRepurposeModal(
            sourceItem = activeRepurposeTarget,
            onGenerate = { targetPlat, targetFmt ->
                onRepurposeContent(activeRepurposeTarget, targetPlat, targetFmt)
            },
            onSaveChildDraft = { result ->
                repurposeTarget = null
                scope.launch {
                    actions.onSaveItem(
                        ContentItemEntity(
                            title = result.title.ifBlank { "${activeRepurposeTarget.title} (${result.platform})" },
                            platform = result.platform,
                            format = result.format,
                            status = ContentStage.SCRIPTING.key,
                            pillar = activeRepurposeTarget.pillar,
                            funnel = activeRepurposeTarget.funnel,
                            hook = result.hook,
                            body = result.body,
                            cta = result.cta,
                            parentContentId = activeRepurposeTarget.id,
                            origin = "repurpose:${activeRepurposeTarget.id}"
                        )
                    )
                    remToast?.success("Draf turunan ${result.platform} disimpan")
                }
            },
            onDismiss = { repurposeTarget = null }
        )
    }

    if (showSchedulePlanner) {
        val unscheduledNow = remember(uiState.items) {
            uiState.items.filter {
                it.scheduledDate.isBlank() && ContentStage.fromKey(it.status) != ContentStage.PUBLISHED
            }
        }
        val itemsMap = remember(uiState.items) { uiState.items.associateBy { it.id } }
        val dates = KontenKuHelpers.weekRangeDates(weekStartDate)
        val weekLabel = if (dates.size == 7) {
            "${formatKontenShortDate(dates.first())} – ${formatKontenShortDate(dates.last())}"
        } else weekStartDate

        KontenKuSchedulePlannerModal(
            weekLabel = weekLabel,
            itemsById = itemsMap,
            isLoading = schedulePlanLoading,
            suggestions = scheduleSuggestions,
            errorText = schedulePlanError,
            onRetry = { triggerSchedulePlanner(unscheduledNow) },
            onApplySelected = { chosen ->
                showSchedulePlanner = false
                scope.launch {
                    chosen.forEach { sug ->
                        actions.onUpdateItemSchedule(sug.itemId, sug.scheduledDate)
                    }
                    remToast?.success("${chosen.size} jadwal diterapkan")
                }
            },
            onDismiss = { showSchedulePlanner = false }
        )
    }

    val dateTarget = datePickerTargetItem
    if (dateTarget != null) {
        val initDate = runCatching { LocalDate.parse(dateTarget.scheduledDate.trim()) }.getOrDefault(LocalDate.now())
        RemDatePickerDialog(
            initialDate = initDate,
            title = "Jadwalkan: ${dateTarget.title.take(28)}",
            onDismiss = { datePickerTargetItem = null },
            onConfirm = { picked ->
                datePickerTargetItem = null
                scope.launch {
                    actions.onUpdateItemSchedule(dateTarget.id, picked.toString())
                    remToast?.success("Dijadwalkan ke ${formatKontenShortDate(picked.toString())}")
                }
            }
        )
    }

    val dayPick = pickForDayTarget
    if (dayPick != null) {
        val unscheduled = remember(uiState.items) {
            uiState.items.filter {
                it.scheduledDate.isBlank() && ContentStage.fromKey(it.status) != ContentStage.PUBLISHED
            }
        }
        KontenKuPickForDayModal(
            targetDate = dayPick,
            unscheduledItems = unscheduled,
            onAssignExisting = { item ->
                pickForDayTarget = null
                scope.launch {
                    actions.onUpdateItemSchedule(item.id, dayPick)
                    remToast?.success("Dijadwalkan ke ${formatKontenShortDate(dayPick)}")
                }
            },
            onCreateNewForDate = {
                pickForDayTarget = null
                editingItem = null
                editorPresetDate = dayPick
                showItemEditor = true
            },
            onDismiss = { pickForDayTarget = null }
        )
    }

    if (showBrandIqEditor) {
        KontenKuBrandIqEditorModal(
            profile = profile,
            onSuggestPillars = onSuggestPillars,
            onSave = { aud, tone, guard, nextPillars ->
                showBrandIqEditor = false
                scope.launch {
                    actions.onSaveProfile(
                        profile.copy(
                            audienceSummary = aud,
                            brandTone = tone,
                            guardrails = guard,
                            pillarsJson = KontenKuHelpers.encodePillars(nextPillars)
                        )
                    )
                    remToast?.success("Brand IQ diperbarui")
                }
            },
            onDismiss = { showBrandIqEditor = false }
        )
    }

    if (showPersonaEditor) {
        KontenKuPersonaEditorModal(
            initial = editingPersona,
            onSave = { dto ->
                showPersonaEditor = false
                val exists = personas.any { it.id == dto.id }
                val next = if (exists) personas.map { if (it.id == dto.id) dto else it } else personas + dto
                editingPersona = null
                scope.launch {
                    actions.onSaveProfile(profile.copy(personasJson = KontenKuHelpers.encodePersonas(next)))
                    remToast?.success("Persona disimpan")
                }
            },
            onDismiss = { showPersonaEditor = false; editingPersona = null }
        )
    }

    if (showCtaEditor) {
        KontenKuCtaEditorModal(
            initial = editingCta,
            onSave = { dto ->
                showCtaEditor = false
                val exists = ctas.any { it.id == dto.id }
                val next = if (exists) ctas.map { if (it.id == dto.id) dto else it } else ctas + dto
                editingCta = null
                scope.launch {
                    actions.onSaveProfile(profile.copy(ctaTemplatesJson = KontenKuHelpers.encodeCtas(next)))
                    remToast?.success("Template CTA disimpan")
                }
            },
            onDismiss = { showCtaEditor = false; editingCta = null }
        )
    }

    if (showHookEditor) {
        KontenKuHookEditorModal(
            initial = editingHook,
            presetHookText = presetHookText,
            onSave = { hookEntity ->
                showHookEditor = false
                editingHook = null
                presetHookText = ""
                scope.launch {
                    actions.onSaveHook(hookEntity)
                    remToast?.success("Hook tersimpan")
                }
            },
            onDismiss = { showHookEditor = false; editingHook = null; presetHookText = "" }
        )
    }

    val activeLearning = learningEditorTarget
    if (activeLearning != null) {
        KontenKuLearningEditorModal(
            item = activeLearning,
            onSave = { updated ->
                learningEditorTarget = null
                scope.launch {
                    actions.onSaveItem(updated)
                    remToast?.success("Catatan hasil disimpan")
                }
            },
            onEvaluateInChat = { updated ->
                learningEditorTarget = null
                scope.launch {
                    actions.onSaveItem(updated)
                    remToast?.success("Catatan hasil disimpan")
                    actions.onStartHandoff(updated, true)
                }
            },
            onDismiss = { learningEditorTarget = null }
        )
    }

    if (showReviewEditor) {
        KontenKuReviewEditorModal(
            onSave = { entry ->
                showReviewEditor = false
                scope.launch {
                    actions.onSaveProfile(profile.copy(reviewsJson = KontenKuHelpers.encodeReviews(reviews + entry)))
                    remToast?.success("Review mingguan disimpan")
                }
            },
            onDismiss = { showReviewEditor = false }
        )
    }

    val delItem = deleteItemTarget
    if (delItem != null) {
        KontenKuConfirmDialog(
            title = "Hapus Draf Konten?",
            subtitle = "“${delItem.title.ifBlank { delItem.platform }}” akan dihapus permanen.",
            onConfirm = {
                deleteItemTarget = null
                scope.launch {
                    actions.onDeleteItem(delItem.id)
                    remToast?.success("Konten dihapus")
                }
            },
            onDismiss = { deleteItemTarget = null }
        )
    }

    val delHook = deleteHookTarget
    if (delHook != null) {
        KontenKuConfirmDialog(
            title = "Hapus Hook?",
            subtitle = "Hook “${delHook.hookText.take(60)}” akan dihapus dari Bank Hook.",
            onConfirm = {
                deleteHookTarget = null
                scope.launch {
                    actions.onDeleteHook(delHook.id)
                    remToast?.success("Hook dihapus")
                }
            },
            onDismiss = { deleteHookTarget = null }
        )
    }

    if (showVoiceDialog) {
        RemVoiceInputDialog(
            profileName = profileName,
            autoSendEnabled = voiceAutoSendEnabled,
            onToggleAutoSend = onToggleVoiceAutoSend,
            onDismiss = { showVoiceDialog = false },
            onResult = { spoken ->
                showVoiceDialog = false
                handleSpokenText(spoken)
            },
            onAutoSendResult = { spoken ->
                showVoiceDialog = false
                handleSpokenText(spoken)
            },
            onFallbackSystemVoice = {
                showVoiceDialog = false
                launchSystemSpeechFallback()
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DapurKontenTabContent(
    items: List<ContentItemEntity>,
    stageFilter: ContentStage?,
    funnelFilter: ContentFunnel?,
    searchQuery: String,
    onStageFilterChange: (ContentStage?) -> Unit,
    onFunnelFilterChange: (ContentFunnel?) -> Unit,
    onSearchChange: (String) -> Unit,
    onRecordVoiceIdea: () -> Unit,
    onAddNew: () -> Unit,
    onOpenItem: (ContentItemEntity) -> Unit,
    onChangeStage: (ContentItemEntity, ContentStage) -> Unit,
    onHookVariations: (ContentItemEntity) -> Unit,
    onRepurpose: (ContentItemEntity) -> Unit,
    onHandoffRem: (ContentItemEntity) -> Unit,
    onDeleteItem: (ContentItemEntity) -> Unit
) {
    val stageCounts = remember(items) {
        ContentStage.entries.associateWith { st ->
            items.count { ContentStage.fromKey(it.status) == st }
        }
    }

    val filtered = remember(items, stageFilter, funnelFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        items.filter { item ->
            val matchStage = stageFilter == null || ContentStage.fromKey(item.status) == stageFilter
            val matchFunnel = funnelFilter == null || ContentFunnel.fromKey(item.funnel) == funnelFilter
            val matchSearch = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.hook.lowercase().contains(q) ||
                item.body.lowercase().contains(q) ||
                item.pillar.lowercase().contains(q) ||
                item.platform.lowercase().contains(q)
            matchStage && matchFunnel && matchSearch
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick Action Row: Search + Voice Ide
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(11.dp))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.Search, null, tint = TextSubtle, modifier = Modifier.size(16.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text("Cari judul, hook, pilar...", color = TextSubtle, fontSize = 12.5.sp)
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = UiSans, fontSize = 12.5.sp, color = TextPrimary),
                            cursorBrush = SolidColor(AppKontenKu),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            Icons.Outlined.Close,
                            "Bersihkan",
                            tint = TextMuted,
                            modifier = Modifier.size(14.dp).clickable { onSearchChange("") }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(AppKontenKu.copy(alpha = 0.14f))
                        .border(1.dp, AppKontenKu.copy(alpha = 0.4f), RoundedCornerShape(11.dp))
                        .clickable(onClick = onRecordVoiceIdea)
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Outlined.Mic, "Rekam Ide Suara", tint = AppKontenKu, modifier = Modifier.size(16.dp))
                    Text("Suara", color = AppKontenKu, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // 4-Stage Pipeline Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PipelineFilterChip(
                    label = "Semua (${items.size})",
                    selected = stageFilter == null,
                    onClick = { onStageFilterChange(null) }
                )
                ContentStage.entries.forEach { st ->
                    PipelineFilterChip(
                        label = "${st.label} (${stageCounts[st] ?: 0})",
                        selected = stageFilter == st,
                        onClick = { onStageFilterChange(if (stageFilter == st) null else st) }
                    )
                }
            }
        }

        // Funnel Filter Chips (User-friendly labels)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ContentFunnel.entries.forEach { fn ->
                    val active = funnelFilter == fn
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) TextPrimary else SecondarySurface)
                            .border(1.dp, if (active) TextPrimary else BorderSubtle, RoundedCornerShape(50))
                            .clickable { onFunnelFilterChange(if (active) null else fn) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = fn.label,
                            color = if (active) DominantBg else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp))
                        .padding(horizontal = 24.dp, vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.Campaign, null, tint = TextSubtle, modifier = Modifier.size(30.dp))
                    Text(
                        text = if (items.isEmpty()) "Dapur Konten masih kosong" else "Tidak ada konten yang cocok",
                        color = TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (items.isEmpty()) {
                            "Catat ide konten pertamamu atau rekam ide suara langsung."
                        } else {
                            "Coba ubah filter status, tujuan, atau kata kunci pencarian."
                        },
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                    if (items.isEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AppKontenKu)
                                    .clickable(onClick = onAddNew)
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text("+ Tambah Draf", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ElevatedSurface)
                                    .border(1.dp, BorderLight, RoundedCornerShape(10.dp))
                                    .clickable(onClick = onRecordVoiceIdea)
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text("Rekam Ide Suara", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                val stage = ContentStage.fromKey(item.status)
                val funnel = ContentFunnel.fromKey(item.funnel)
                val nextStage = ContentStage.entries[(ContentStage.entries.indexOf(stage) + 1) % ContentStage.entries.size]

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                        .clickable { onOpenItem(item) }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Header Badges
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            MiniBadge(
                                text = "${item.platform} · ${item.format}",
                                bg = ElevatedSurface,
                                fg = TextPrimary
                            )
                            MiniBadge(
                                text = funnel.label,
                                bg = AppKontenKu.copy(alpha = 0.14f),
                                fg = AppKontenKu
                            )
                            if (item.pillar.isNotBlank()) {
                                MiniBadge(text = item.pillar, bg = ElevatedSurface, fg = TextMuted)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(stageColor(stage).copy(alpha = 0.15f))
                                    .border(1.dp, stageColor(stage).copy(alpha = 0.35f), RoundedCornerShape(50))
                                    .clickable { onChangeStage(item, nextStage) }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(stage.label, color = stageColor(stage), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .clickable { onDeleteItem(item) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, "Hapus", tint = TextSubtle, modifier = Modifier.size(15.dp))
                            }
                        }
                    }

                    Text(
                        text = item.title.ifBlank { "(Tanpa judul)" },
                        fontFamily = UiSans,
                        color = TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (item.hook.isNotBlank()) {
                        Text(
                            text = "Pembuka: ${item.hook}",
                            color = TextPrimary.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (item.body.isNotBlank()) {
                        Text(
                            text = item.body,
                            color = TextMuted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (item.scheduledDate.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.CalendarToday, null, tint = TextMuted, modifier = Modifier.size(12.dp))
                            Text(
                                text = "Tayang: ${formatKontenShortDate(item.scheduledDate)}",
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                            if (!item.dailyOsTodoId.isNullOrBlank()) {
                                Text("· Sinkron Daily OS", color = AppDailyOs, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    HorizontalDivider(color = BorderSubtle)

                    // Action Buttons Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CardActionChip(
                            icon = Icons.Outlined.AutoAwesome,
                            label = "3 Variasi Pembuka",
                            tint = AppKontenKu,
                            onClick = { onHookVariations(item) }
                        )
                        CardActionChip(
                            icon = Icons.Outlined.SwapHoriz,
                            label = "Ubah Format",
                            tint = TextPrimary,
                            onClick = { onRepurpose(item) }
                        )
                        CardActionChip(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            label = "Poles Bareng Rem",
                            tint = AppKontenKu,
                            onClick = { onHandoffRem(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JadwalTabContent(
    items: List<ContentItemEntity>,
    weekStartDate: String,
    onShiftWeek: (Int) -> Unit,
    onResetWeek: () -> Unit,
    onPlanWithAi: (List<ContentItemEntity>) -> Unit,
    onOpenDayPicker: (String) -> Unit,
    onEditItemDate: (ContentItemEntity) -> Unit,
    onClearItemDate: (ContentItemEntity) -> Unit,
    onSyncToDailyOs: (ContentItemEntity) -> Unit,
    onOpenItem: (ContentItemEntity) -> Unit,
    onStressTestTarget: () -> Unit = {}
) {
    val weekDates = remember(weekStartDate) { KontenKuHelpers.weekRangeDates(weekStartDate) }
    val funnelCounts = remember(items, weekStartDate) {
        KontenKuHelpers.weeklyFunnelCounts(items, weekStartDate)
    }
    val pillarCounts = remember(items, weekStartDate) {
        KontenKuHelpers.weeklyPillarCounts(items, weekStartDate)
    }
    val unscheduled = remember(items) {
        items.filter { it.scheduledDate.isBlank() && ContentStage.fromKey(it.status) != ContentStage.PUBLISHED }
    }
    val itemsByDate = remember(items, weekDates) {
        val set = weekDates.toSet()
        items.filter { it.scheduledDate.trim() in set }.groupBy { it.scheduledDate.trim() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Week Header + AI Schedule Button
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SecondarySurface)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(ElevatedSurface)
                            .clickable { onShiftWeek(-1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.ChevronLeft, "Minggu Sebelumnya", tint = TextPrimary, modifier = Modifier.size(18.dp))
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable(onClick = onResetWeek)
                    ) {
                        val rangeLabel = if (weekDates.size == 7) {
                            "${formatKontenShortDate(weekDates.first())} – ${formatKontenShortDate(weekDates.last())}"
                        } else weekStartDate
                        Text(rangeLabel, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        Text("Ketuk untuk kembali ke minggu ini", color = TextSubtle, fontSize = 10.5.sp)
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(ElevatedSurface)
                            .clickable { onShiftWeek(1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.ChevronRight, "Minggu Berikutnya", tint = TextPrimary, modifier = Modifier.size(18.dp))
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(AppKontenKu)
                        .clickable { onPlanWithAi(unscheduled) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Bantu Atur Jadwal (${unscheduled.size} draf belum terjadwal)",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(ElevatedSurface)
                        .border(1.dp, AppKontenKu.copy(alpha = 0.4f), RoundedCornerShape(11.dp))
                        .clickable(onClick = onStressTestTarget)
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Uji Target Konten Mingguan (0-Token)",
                        color = AppKontenKu,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Balance Bars (3 Funnel + Pillar Breakdown)
        item {
            val totalScheduled = funnelCounts.values.sum().coerceAtLeast(1)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SecondarySurface)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("KESEIMBANGAN 3 TUJUAN MINGGU INI", color = TextMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                ContentFunnel.entries.forEach { fn ->
                    val count = funnelCounts[fn] ?: 0
                    val frac = if (funnelCounts.values.sum() == 0) 0f else (count.toFloat() / totalScheduled.toFloat()).coerceIn(0.05f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(fn.label, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("$count konten", color = TextMuted, fontSize = 11.5.sp)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(ElevatedSurface)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(funnelColor(fn))
                            )
                        }
                    }
                }

                if (pillarCounts.isNotEmpty()) {
                    HorizontalDivider(color = BorderSubtle)
                    Text("SEBARAN PILAR MINGGU INI", color = TextMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        pillarCounts.entries.forEach { (pil, cnt) ->
                            MiniBadge(text = "$pil: $cnt", bg = ElevatedSurface, fg = TextPrimary)
                        }
                    }
                }
            }
        }

        // 7-Day Senin–Minggu Cards
        items(weekDates, key = { it }) { dateStr ->
            val dayItems = itemsByDate[dateStr].orEmpty()
            val formattedDay = remember(dateStr) {
                runCatching {
                    LocalDate.parse(dateStr).format(dayHeaderFmt).replaceFirstChar { it.uppercase() }
                }.getOrDefault(dateStr)
            }
            val isToday = dateStr == LocalDate.now().toString()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SecondarySurface)
                    .border(
                        1.dp,
                        if (isToday) AppKontenKu.copy(alpha = 0.55f) else BorderSubtle,
                        RoundedCornerShape(14.dp)
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(formattedDay, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        if (isToday) {
                            MiniBadge(text = "Hari Ini", bg = AppKontenKu.copy(alpha = 0.16f), fg = AppKontenKu)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ElevatedSurface)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { onOpenDayPicker(dateStr) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Add, "Jadwalkan di $dateStr", tint = AppKontenKu, modifier = Modifier.size(16.dp))
                    }
                }

                if (dayItems.isEmpty()) {
                    Text("Belum ada jadwal tayang.", color = TextSubtle, fontSize = 11.5.sp)
                } else {
                    dayItems.forEach { item ->
                        val synced = !item.dailyOsTodoId.isNullOrBlank()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElevatedSurface)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                .clickable { onOpenItem(item) }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.title.ifBlank { "(Tanpa judul)" },
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.platform} · ${ContentStage.fromKey(item.status).label}",
                                    color = TextMuted,
                                    fontSize = 10.5.sp
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (synced) AppDailyOs.copy(alpha = 0.14f) else SecondarySurface)
                                        .border(
                                            1.dp,
                                            if (synced) AppDailyOs.copy(alpha = 0.4f) else BorderSubtle,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { onSyncToDailyOs(item) }
                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (synced) Icons.Outlined.CheckCircle else Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = if (synced) AppDailyOs else TextPrimary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (synced) "Perbarui Daily OS" else "Kirim ke Daily OS",
                                        color = if (synced) AppDailyOs else TextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(SecondarySurface)
                                        .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                                        .clickable { onEditItemDate(item) }
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Text("Pindah", color = TextMuted, fontSize = 11.sp)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(SecondarySurface)
                                        .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                                        .clickable { onClearItemDate(item) }
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Text("Lepas", color = TextSubtle, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Unscheduled Backlog Quick List
        if (unscheduled.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "BELUM TERJADWAL (${unscheduled.size})",
                        color = TextMuted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                    unscheduled.take(10).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElevatedSurface)
                                .clickable { onEditItemDate(item) }
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title.ifBlank { "(Tanpa judul)" }, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${item.platform} · ${ContentFunnel.fromKey(item.funnel).label}", color = TextMuted, fontSize = 10.5.sp)
                            }
                            Text("Jadwalkan", color = AppKontenKu, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfilCatatanTabContent(
    uiState: KontenKuUiState,
    pillars: List<String>,
    personas: List<ContentPersonaDto>,
    ctas: List<ContentCtaTemplateDto>,
    reviews: List<ContentReviewEntryDto>,
    hookPatternFilter: HookPattern?,
    onHookPatternFilterChange: (HookPattern?) -> Unit,
    onEditBrandIq: () -> Unit,
    onAddPersona: () -> Unit,
    onEditPersona: (ContentPersonaDto) -> Unit,
    onDeletePersona: (ContentPersonaDto) -> Unit,
    onAddCta: () -> Unit,
    onEditCta: (ContentCtaTemplateDto) -> Unit,
    onDeleteCta: (ContentCtaTemplateDto) -> Unit,
    onAddHook: () -> Unit,
    onRecordVoiceHook: () -> Unit,
    onHookToDraft: (ContentHookEntity) -> Unit,
    onEditHook: (ContentHookEntity) -> Unit,
    onDeleteHook: (ContentHookEntity) -> Unit,
    onEditLearning: (ContentItemEntity) -> Unit,
    onEvaluateInChat: (ContentItemEntity) -> Unit,
    onAddReview: () -> Unit
) {
    val profile = uiState.profile
    val publishedItems = remember(uiState.items) {
        uiState.items.filter { ContentStage.fromKey(it.status) == ContentStage.PUBLISHED }
    }
    val filteredHooks = remember(uiState.hooks, hookPatternFilter) {
        if (hookPatternFilter == null) uiState.hooks
        else uiState.hooks.filter { HookPattern.fromKey(it.patternType) == hookPatternFilter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Brand IQ & Pilar
        item {
            SectionCard(
                title = "BRAND IQ & PILAR KONTEN",
                actionLabel = "Edit",
                onAction = onEditBrandIq
            ) {
                ProfileLine("Audiens", profile.audienceSummary.ifBlank { "Belum diatur" })
                ProfileLine("Gaya Bahasa", profile.brandTone.ifBlank { "Belum diatur" })
                ProfileLine("Guardrails", profile.guardrails.ifBlank { "Belum ada batasan" })
                if (pillars.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        pillars.forEach { p ->
                            MiniBadge(text = p, bg = AppKontenKu.copy(alpha = 0.14f), fg = AppKontenKu)
                        }
                    }
                }
            }
        }

        // 2. Persona Audiens
        item {
            SectionCard(
                title = "PERSONA AUDIENS (${personas.size})",
                actionLabel = "+ Persona",
                onAction = onAddPersona
            ) {
                if (personas.isEmpty()) {
                    Text("Belum ada persona. Tambahkan profil audiens spesifik agar hook & skrip lebih kena.", color = TextMuted, fontSize = 12.sp)
                } else {
                    personas.forEach { p ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(ElevatedSurface)
                                .clickable { onEditPersona(p) }
                                .padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (p.ageRange.isNotBlank()) "${p.name} · ${p.ageRange}" else p.name,
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    "Hapus Persona",
                                    tint = TextSubtle,
                                    modifier = Modifier.size(16.dp).clickable { onDeletePersona(p) }
                                )
                            }
                            if (p.painPoints.isNotEmpty()) {
                                Text("Pain: ${p.painPoints.joinToString(", ")}", color = TextMuted, fontSize = 11.5.sp)
                            }
                            if (p.favoriteWords.isNotBlank()) {
                                Text("Bahasa akrab: ${p.favoriteWords}", color = TextSubtle, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        // 3. CTA Library
        item {
            SectionCard(
                title = "CTA LIBRARY (${ctas.size})",
                actionLabel = "+ CTA",
                onAction = onAddCta
            ) {
                if (ctas.isEmpty()) {
                    Text("Belum ada template ajakan bertindak.", color = TextMuted, fontSize = 12.sp)
                } else {
                    ctas.forEach { c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(ElevatedSurface)
                                .clickable { onEditCta(c) }
                                .padding(11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(c.label, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    MiniBadge(text = ContentFunnel.fromKey(c.funnel).label, bg = AppKontenKu.copy(alpha = 0.14f), fg = AppKontenKu)
                                }
                                Text(c.text, color = TextMuted, fontSize = 11.5.sp, lineHeight = 16.sp)
                            }
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                "Hapus CTA",
                                tint = TextSubtle,
                                modifier = Modifier.size(16.dp).clickable { onDeleteCta(c) }
                            )
                        }
                    }
                }
            }
        }

        // 4. Bank Hook + Rekam Ide Suara
        item {
            SectionCard(
                title = "BANK HOOK (${uiState.hooks.size})",
                actionLabel = "+ Hook",
                onAction = onAddHook
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AppKontenKu.copy(alpha = 0.14f))
                            .border(1.dp, AppKontenKu.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onRecordVoiceHook)
                            .padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Mic, null, tint = AppKontenKu, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Rekam Ide Suara", color = AppKontenKu, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PipelineFilterChip(
                        label = "Semua",
                        selected = hookPatternFilter == null,
                        onClick = { onHookPatternFilterChange(null) }
                    )
                    HookPattern.entries.forEach { pat ->
                        PipelineFilterChip(
                            label = pat.label,
                            selected = hookPatternFilter == pat,
                            onClick = { onHookPatternFilterChange(if (hookPatternFilter == pat) null else pat) }
                        )
                    }
                }

                if (filteredHooks.isEmpty()) {
                    Text("Belum ada hook tersimpan.", color = TextMuted, fontSize = 12.sp)
                } else {
                    filteredHooks.forEach { h ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(ElevatedSurface)
                                .clickable { onEditHook(h) }
                                .padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MiniBadge(text = HookPattern.fromKey(h.patternType).label, bg = AppKontenKu.copy(alpha = 0.14f), fg = AppKontenKu)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Jadikan Draf",
                                        color = AppKontenKu,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { onHookToDraft(h) }
                                    )
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        "Hapus Hook",
                                        tint = TextSubtle,
                                        modifier = Modifier.size(15.dp).clickable { onDeleteHook(h) }
                                    )
                                }
                            }
                            Text(h.hookText, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp)
                            if (h.notes.isNotBlank()) {
                                Text(h.notes, color = TextMuted, fontSize = 11.sp)
                            }
                            if (h.sourceUrl.isNotBlank()) {
                                Text(h.sourceUrl, color = TextSubtle, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // 5. Catatan Hasil (PUBLISHED items) & Evaluasi di Chat Rem
        item {
            SectionCard(
                title = "CATATAN HASIL TAYANG (${publishedItems.size})",
                actionLabel = "Review Mingguan",
                onAction = onAddReview
            ) {
                if (publishedItems.isEmpty()) {
                    Text(
                        "Belum ada konten berstatus Sudah Tayang. Ubah status draf ke Sudah Tayang untuk mencatat hasil & evaluasi bareng Rem.",
                        color = TextMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                } else {
                    publishedItems.forEach { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(ElevatedSurface)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.title.ifBlank { "(Tanpa judul)" },
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${item.platform} · ${item.format} · ${ContentFunnel.fromKey(item.funnel).label}",
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                            if (item.targetNote.isNotBlank()) {
                                Text("Target: ${item.targetNote}", color = TextMuted, fontSize = 11.5.sp)
                            }
                            if (item.actualNote.isNotBlank()) {
                                Text("Aktual: ${item.actualNote}", color = TextPrimary, fontSize = 11.5.sp)
                            }
                            if (item.learningNote.isNotBlank()) {
                                Text("Insight: ${item.learningNote}", color = SemanticSuccess, fontSize = 11.5.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CardActionChip(
                                    icon = Icons.Outlined.Edit,
                                    label = "Catat Hasil",
                                    tint = TextPrimary,
                                    onClick = { onEditLearning(item) }
                                )
                                CardActionChip(
                                    icon = Icons.Outlined.ChatBubbleOutline,
                                    label = "Evaluasi di Chat Rem",
                                    tint = AppKontenKu,
                                    onClick = { onEvaluateInChat(item) }
                                )
                            }
                        }
                    }
                }

                if (reviews.isNotEmpty()) {
                    HorizontalDivider(color = BorderSubtle)
                    Text("RIWAYAT REVIEW MINGGUAN", color = TextMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                    reviews.reversed().forEach { r ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(ElevatedSurface)
                                .padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(formatKontenShortDate(r.date).ifBlank { r.date }, color = AppKontenKu, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            if (r.summary.isNotBlank()) {
                                Text(r.summary, color = TextPrimary, fontSize = 12.sp, lineHeight = 17.sp)
                            }
                            if (r.kept.isNotEmpty()) {
                                Text("Pertahankan: ${r.kept.joinToString("; ")}", color = SemanticSuccess, fontSize = 11.sp)
                            }
                            if (r.stopped.isNotEmpty()) {
                                Text("Hentikan: ${r.stopped.joinToString("; ")}", color = SemanticDanger, fontSize = 11.sp)
                            }
                            if (r.iterate.isNotEmpty()) {
                                Text("Eksperimen: ${r.iterate.joinToString("; ")}", color = SemanticWarning, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SecondarySurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = TextMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
            if (actionLabel != null && onAction != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AppKontenKu.copy(alpha = 0.14f))
                        .clickable(onClick = onAction)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(actionLabel, color = AppKontenKu, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        content()
    }
}

@Composable
private fun ProfileLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = TextSubtle, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = TextPrimary, fontSize = 12.5.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun PipelineFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) AppKontenKu else SecondarySurface)
            .border(1.dp, if (selected) AppKontenKu else BorderSubtle, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else TextMuted,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun MiniBadge(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, color = fg, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CardActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(ElevatedSurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(13.dp))
        Text(label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun stageColor(stage: ContentStage): Color = when (stage) {
    ContentStage.IDEA -> Color(0xFF94A3B8)
    ContentStage.SCRIPTING -> SemanticWarning
    ContentStage.READY -> AppKontenKu
    ContentStage.PUBLISHED -> SemanticSuccess
}

private fun funnelColor(funnel: ContentFunnel): Color = when (funnel) {
    ContentFunnel.TOFU -> Color(0xFF38BDF8)
    ContentFunnel.MOFU -> Color(0xFFF59E0B)
    ContentFunnel.BOFU -> AppKontenKu
}
