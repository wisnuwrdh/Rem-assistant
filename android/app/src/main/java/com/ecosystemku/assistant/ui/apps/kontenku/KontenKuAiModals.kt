package com.ecosystemku.assistant.ui.apps.kontenku

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ecosystemku.assistant.data.local.ContentHookEntity
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.network.HookVariationOption
import com.ecosystemku.assistant.data.network.PlannedScheduleSuggestion
import com.ecosystemku.assistant.data.network.RepurposeDraftResult
import com.ecosystemku.assistant.ui.components.RemDatePickerDialog
import com.ecosystemku.assistant.ui.theme.AppKontenKu
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.SemanticSuccess
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
internal fun KontenKuHookVariationsModal(
    item: ContentItemEntity,
    isLoading: Boolean,
    options: List<HookVariationOption>,
    errorText: String?,
    onRetry: () -> Unit,
    onApplyHook: (String) -> Unit,
    onSaveToBankHook: (HookVariationOption) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderLight, RoundedCornerShape(22.dp))
                .padding(20.dp)
        ) {
            ModalHeader(
                title = "3 Variasi Pembuka",
                subtitle = item.title.ifBlank { item.platform },
                onDismiss = onDismiss
            )
            Spacer(modifier = Modifier.height(14.dp))

            when {
                isLoading -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = AppKontenKu, modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                        Text("Rem sedang meracik 3 variasi pembuka...", color = TextMuted, fontSize = 12.5.sp)
                    }
                }
                errorText != null -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(errorText, color = SemanticDanger, fontSize = 12.5.sp, lineHeight = 18.sp)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElevatedSurface)
                                .border(1.dp, BorderLight, RoundedCornerShape(10.dp))
                                .clickable(onClick = onRetry)
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text("Coba Lagi", color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        options.forEach { opt ->
                            val patLabel = HookPattern.fromKey(opt.pattern).label
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ElevatedSurface)
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                                    .padding(13.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(AppKontenKu.copy(alpha = 0.16f))
                                        .padding(horizontal = 9.dp, vertical = 3.dp)
                                ) {
                                    Text(patLabel, color = AppKontenKu, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Text(opt.hookText, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
                                if (opt.angleNote.isNotBlank()) {
                                    Text(opt.angleNote, color = TextMuted, fontSize = 11.5.sp, lineHeight = 16.sp)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(AppKontenKu)
                                            .clickable { onApplyHook(opt.hookText) }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Pakai Pembuka", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(SecondarySurface)
                                            .border(1.dp, BorderLight, RoundedCornerShape(9.dp))
                                            .clickable { onSaveToBankHook(opt) }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("+ Bank Hook", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KontenKuRepurposeModal(
    sourceItem: ContentItemEntity,
    onGenerate: suspend (targetPlatform: String, targetFormat: String) -> Result<RepurposeDraftResult>,
    onSaveChildDraft: (RepurposeDraftResult) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val platforms = remember { KontenKuHelpers.PLATFORM_FORMATS.keys.toList() }
    val initialPlatform = remember(sourceItem) {
        platforms.firstOrNull { !it.equals(sourceItem.platform, ignoreCase = true) } ?: "Instagram"
    }
    var targetPlatform by remember(sourceItem) { mutableStateOf(initialPlatform) }
    var targetFormat by remember(sourceItem) {
        mutableStateOf(KontenKuHelpers.PLATFORM_FORMATS[initialPlatform]?.firstOrNull() ?: "Post")
    }
    var isLoading by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<RepurposeDraftResult?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderLight, RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            ModalHeader(
                title = "Ubah Format Konten",
                subtitle = "Sumber: ${sourceItem.platform} (${sourceItem.format})",
                onDismiss = onDismiss
            )
            Spacer(modifier = Modifier.height(14.dp))

            KontenFieldLabel("PLATFORM TARGET")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                platforms.forEach { p ->
                    KontenSelectChip(
                        label = p,
                        selected = targetPlatform.equals(p, ignoreCase = true),
                        onClick = {
                            targetPlatform = p
                            val fmts = KontenKuHelpers.PLATFORM_FORMATS[p].orEmpty()
                            if (fmts.isNotEmpty() && targetFormat !in fmts) {
                                targetFormat = fmts.first()
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            KontenFieldLabel("FORMAT TARGET")
            val fmts = KontenKuHelpers.PLATFORM_FORMATS[targetPlatform] ?: listOf("Post")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                fmts.forEach { f ->
                    KontenSelectChip(
                        label = f,
                        selected = targetFormat.equals(f, ignoreCase = true),
                        onClick = { targetFormat = f }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(AppKontenKu)
                    .clickable(enabled = !isLoading) {
                        isLoading = true
                        errorText = null
                        scope.launch {
                            val res = onGenerate(targetPlatform, targetFormat)
                            isLoading = false
                            res.onSuccess { preview = it }
                                .onFailure { errorText = it.message ?: "Gagal mengadaptasi konten." }
                        }
                    }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (isLoading) "Mengadaptasi konten..." else "Adaptasikan ke $targetPlatform ($targetFormat)",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (isLoading) {
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = AppKontenKu, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Menyesuaikan ritme & struktur...", color = TextMuted, fontSize = 12.sp)
                }
            }

            if (errorText != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(errorText.orEmpty(), color = SemanticDanger, fontSize = 12.5.sp)
            }

            val draft = preview
            if (draft != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ElevatedSurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("${draft.platform} · ${draft.format}", color = AppKontenKu, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    if (draft.title.isNotBlank()) {
                        Text(draft.title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    if (draft.hook.isNotBlank()) {
                        Text("Pembuka: ${draft.hook}", color = TextPrimary, fontSize = 12.5.sp, lineHeight = 18.sp)
                    }
                    if (draft.body.isNotBlank()) {
                        Text(draft.body, color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                    if (draft.cta.isNotBlank()) {
                        Text("CTA: ${draft.cta}", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(SemanticSuccess)
                        .clickable { onSaveChildDraft(draft) }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Simpan sebagai Draf Turunan", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun KontenKuSchedulePlannerModal(
    weekLabel: String,
    itemsById: Map<Long, ContentItemEntity>,
    isLoading: Boolean,
    suggestions: List<PlannedScheduleSuggestion>,
    errorText: String?,
    onRetry: () -> Unit,
    onApplySelected: (List<PlannedScheduleSuggestion>) -> Unit,
    onDismiss: () -> Unit
) {
    val checkedMap = remember(suggestions) {
        mutableStateMapOf<Long, Boolean>().apply {
            suggestions.forEach { put(it.itemId, true) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderLight, RoundedCornerShape(22.dp))
                .padding(20.dp)
        ) {
            ModalHeader(
                title = "Bantu Atur Jadwal AI",
                subtitle = weekLabel,
                onDismiss = onDismiss
            )
            Spacer(modifier = Modifier.height(14.dp))

            when {
                isLoading -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(color = AppKontenKu, modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                        Text("Menyeimbangkan tujuan & pilar minggu ini...", color = TextMuted, fontSize = 12.5.sp)
                    }
                }
                errorText != null -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(errorText, color = SemanticDanger, fontSize = 12.5.sp)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElevatedSurface)
                                .border(1.dp, BorderLight, RoundedCornerShape(10.dp))
                                .clickable(onClick = onRetry)
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text("Coba Lagi", color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                suggestions.isEmpty() -> {
                    Text(
                        "Belum ada saran jadwal baru untuk item yang belum terjadwal.",
                        color = TextMuted,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        suggestions.forEach { sug ->
                            val item = itemsById[sug.itemId]
                            val checked = checkedMap[sug.itemId] ?: true
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ElevatedSurface)
                                    .border(
                                        1.dp,
                                        if (checked) AppKontenKu.copy(alpha = 0.55f) else BorderSubtle,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { checkedMap[sug.itemId] = !checked }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (checked) AppKontenKu else SecondarySurface)
                                        .border(1.dp, if (checked) AppKontenKu else BorderLight, RoundedCornerShape(6.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (checked) {
                                        Icon(Icons.Outlined.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = item?.title?.ifBlank { "Konten #${sug.itemId}" } ?: "Konten #${sug.itemId}",
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${formatKontenShortDate(sug.scheduledDate)} (${sug.scheduledDate})" +
                                            if (item != null) " · ${item.platform} · ${ContentFunnel.fromKey(item.funnel).label}" else "",
                                        color = AppKontenKu,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (sug.reason.isNotBlank()) {
                                        Text(sug.reason, color = TextMuted, fontSize = 11.5.sp, lineHeight = 16.sp)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    val selected = suggestions.filter { checkedMap[it.itemId] == true }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (selected.isNotEmpty()) AppKontenKu else ElevatedSurface)
                            .clickable(enabled = selected.isNotEmpty()) { onApplySelected(selected) }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Terapkan ${selected.size} Jadwal Terpilih",
                            color = if (selected.isNotEmpty()) Color.White else TextSubtle,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun KontenKuAiOverlays(
    uiState: KontenKuUiState,
    actions: KontenKuActions,
    weekStartDate: String,
    hookVarTarget: ContentItemEntity?,
    hookVarLoading: Boolean,
    hookVarOptions: List<HookVariationOption>,
    hookVarError: String?,
    onRetryHookVariations: (ContentItemEntity) -> Unit,
    onDismissHookVar: () -> Unit,
    repurposeTarget: ContentItemEntity?,
    onRepurposeContent: suspend (ContentItemEntity, String, String) -> Result<RepurposeDraftResult>,
    onDismissRepurpose: () -> Unit,
    showSchedulePlanner: Boolean,
    schedulePlanLoading: Boolean,
    scheduleSuggestions: List<PlannedScheduleSuggestion>,
    schedulePlanError: String?,
    onRetrySchedulePlanner: (List<ContentItemEntity>) -> Unit,
    onDismissSchedulePlanner: () -> Unit,
    datePickerTargetItem: ContentItemEntity?,
    onDismissDatePicker: () -> Unit,
    pickForDayTarget: String?,
    onDismissPickForDay: () -> Unit,
    onCreateNewForDate: (String) -> Unit,
    onToastSuccess: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val activeHookVarTarget = hookVarTarget
    if (activeHookVarTarget != null) {
        KontenKuHookVariationsModal(
            item = activeHookVarTarget,
            isLoading = hookVarLoading,
            options = hookVarOptions,
            errorText = hookVarError,
            onRetry = { onRetryHookVariations(activeHookVarTarget) },
            onApplyHook = { newHook ->
                onDismissHookVar()
                scope.launch {
                    actions.onSaveItem(activeHookVarTarget.copy(hook = newHook))
                    onToastSuccess("Pembuka diterapkan ke draf")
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
                    onToastSuccess("Tersimpan ke Bank Hook")
                }
            },
            onDismiss = { onDismissHookVar() }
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
                onDismissRepurpose()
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
                    onToastSuccess("Draf turunan ${result.platform} disimpan")
                }
            },
            onDismiss = { onDismissRepurpose() }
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
            onRetry = { onRetrySchedulePlanner(unscheduledNow) },
            onApplySelected = { chosen ->
                onDismissSchedulePlanner()
                scope.launch {
                    chosen.forEach { sug ->
                        actions.onUpdateItemSchedule(sug.itemId, sug.scheduledDate)
                    }
                    onToastSuccess("${chosen.size} jadwal diterapkan")
                }
            },
            onDismiss = { onDismissSchedulePlanner() }
        )
    }

    val dateTarget = datePickerTargetItem
    if (dateTarget != null) {
        val initDate = runCatching { LocalDate.parse(dateTarget.scheduledDate.trim()) }.getOrDefault(LocalDate.now())
        RemDatePickerDialog(
            initialDate = initDate,
            title = "Jadwalkan: ${dateTarget.title.take(28)}",
            onDismiss = { onDismissDatePicker() },
            onConfirm = { picked ->
                onDismissDatePicker()
                scope.launch {
                    actions.onUpdateItemSchedule(dateTarget.id, picked.toString())
                    onToastSuccess("Dijadwalkan ke ${formatKontenShortDate(picked.toString())}")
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
                onDismissPickForDay()
                scope.launch {
                    actions.onUpdateItemSchedule(item.id, dayPick)
                    onToastSuccess("Dijadwalkan ke ${formatKontenShortDate(dayPick)}")
                }
            },
            onCreateNewForDate = {
                onCreateNewForDate(dayPick)
            },
            onDismiss = onDismissPickForDay
        )
    }
}
