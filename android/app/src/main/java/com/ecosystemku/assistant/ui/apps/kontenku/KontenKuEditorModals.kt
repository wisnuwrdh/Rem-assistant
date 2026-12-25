package com.ecosystemku.assistant.ui.apps.kontenku

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ecosystemku.assistant.data.local.ContentHookEntity
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.local.ContentProfileEntity
import com.ecosystemku.assistant.ui.asisten.RemVoiceInputDialog
import com.ecosystemku.assistant.ui.components.RemDatePickerDialog
import com.ecosystemku.assistant.ui.theme.AppKontenKu
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val idDateFmt = DateTimeFormatter.ofPattern("EEE, dd MMM", Locale("in", "ID"))

internal fun formatKontenShortDate(rawDate: String): String {
    val clean = rawDate.trim()
    if (clean.isEmpty()) return ""
    return runCatching {
        LocalDate.parse(clean).format(idDateFmt)
    }.getOrDefault(clean)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KontenKuItemEditorModal(
    initialItem: ContentItemEntity?,
    presetScheduledDate: String = "",
    profilePillars: List<String>,
    ctaTemplates: List<ContentCtaTemplateDto>,
    hooks: List<ContentHookEntity>,
    onDismiss: () -> Unit,
    onSave: (ContentItemEntity) -> Unit
) {
    val isEditing = initialItem != null && initialItem.id > 0L
    val platforms = remember { KontenKuHelpers.PLATFORM_FORMATS.keys.toList() }

    var title by remember(initialItem) { mutableStateOf(initialItem?.title.orEmpty()) }
    var platform by remember(initialItem) {
        mutableStateOf(initialItem?.platform?.ifBlank { "TikTok" } ?: "TikTok")
    }
    var format by remember(initialItem) {
        val defFormats = KontenKuHelpers.PLATFORM_FORMATS[initialItem?.platform?.ifBlank { "TikTok" } ?: "TikTok"].orEmpty()
        mutableStateOf(initialItem?.format?.ifBlank { defFormats.firstOrNull() ?: "Video" } ?: "Video")
    }
    var stage by remember(initialItem) {
        mutableStateOf(ContentStage.fromKey(initialItem?.status))
    }
    var pillar by remember(initialItem) { mutableStateOf(initialItem?.pillar.orEmpty()) }
    var funnel by remember(initialItem) {
        mutableStateOf(ContentFunnel.fromKey(initialItem?.funnel))
    }
    var hook by remember(initialItem) { mutableStateOf(initialItem?.hook.orEmpty()) }
    var body by remember(initialItem) { mutableStateOf(initialItem?.body.orEmpty()) }
    var cta by remember(initialItem) { mutableStateOf(initialItem?.cta.orEmpty()) }
    var scheduledDate by remember(initialItem, presetScheduledDate) {
        mutableStateOf(initialItem?.scheduledDate?.ifBlank { presetScheduledDate } ?: presetScheduledDate)
    }
    var targetNote by remember(initialItem) { mutableStateOf(initialItem?.targetNote.orEmpty()) }
    var actualNote by remember(initialItem) { mutableStateOf(initialItem?.actualNote.orEmpty()) }
    var learningNote by remember(initialItem) { mutableStateOf(initialItem?.learningNote.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderLight, RoundedCornerShape(22.dp))
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                ModalHeader(
                    title = if (isEditing) "Edit Draf Konten" else "Draf Konten Baru",
                    onDismiss = onDismiss
                )
                Spacer(modifier = Modifier.height(14.dp))

                KontenFieldLabel("JUDUL / TOPIK")
                KontenTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = "Mis. 3 Kesalahan Pemula Saat Mulai..."
                )

                Spacer(modifier = Modifier.height(12.dp))

                ItemEditorClassificationFields(
                    platforms = platforms,
                    platform = platform,
                    format = format,
                    stage = stage,
                    funnel = funnel,
                    pillar = pillar,
                    profilePillars = profilePillars,
                    onSelectPlatform = { p ->
                        platform = p
                        val available = KontenKuHelpers.PLATFORM_FORMATS[p].orEmpty()
                        if (available.isNotEmpty() && format !in available) {
                            format = available.first()
                        }
                    },
                    onSelectFormat = { format = it },
                    onSelectStage = { stage = it },
                    onSelectFunnel = { funnel = it },
                    onPillarChange = { pillar = it }
                )

                Spacer(modifier = Modifier.height(12.dp))
                KontenFieldLabel("PEMBUKA (HOOK)")
                KontenTextField(
                    value = hook,
                    onValueChange = { hook = it },
                    placeholder = "Kalimat 3 detik pertama yang bikin berhenti scroll...",
                    singleLine = false,
                    minLines = 2
                )
                if (hooks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        hooks.take(8).forEach { h ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ElevatedSurface)
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { hook = h.hookText }
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "+ ${h.hookText}",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                KontenFieldLabel("ISI / OUTLINE SKRIP")
                KontenTextField(
                    value = body,
                    onValueChange = { body = it },
                    placeholder = "Poin-poin utama, cerita, atau naskah lengkap...",
                    singleLine = false,
                    minLines = 4
                )

                Spacer(modifier = Modifier.height(12.dp))
                KontenFieldLabel("AJAKAN BERTINDAK (CTA)")
                KontenTextField(
                    value = cta,
                    onValueChange = { cta = it },
                    placeholder = "Mis. Simpan postingan ini atau cek link di bio",
                    singleLine = false,
                    minLines = 2
                )
                if (ctaTemplates.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ctaTemplates.forEach { tpl ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ElevatedSurface)
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { cta = tpl.text }
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "+ ${tpl.label}",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                KontenFieldLabel("JADWAL TAYANG (OPSIONAL)")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElevatedSurface)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                            .clickable { showDatePicker = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.CalendarToday, null, tint = AppKontenKu, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (scheduledDate.isBlank()) "Pilih tanggal tayang..." else formatKontenShortDate(scheduledDate) + " ($scheduledDate)",
                            color = if (scheduledDate.isBlank()) TextSubtle else TextPrimary,
                            fontSize = 12.5.sp
                        )
                    }
                    if (scheduledDate.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElevatedSurface)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                .clickable { scheduledDate = "" }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("Hapus", color = TextMuted, fontSize = 12.sp)
                        }
                    }
                }

                if (stage == ContentStage.PUBLISHED || targetNote.isNotBlank() || actualNote.isNotBlank() || learningNote.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    KontenFieldLabel("TARGET & CATATAN HASIL")
                    KontenTextField(
                        value = targetNote,
                        onValueChange = { targetNote = it },
                        placeholder = "Target konten (mis. 500 save, 10 DM)"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    KontenTextField(
                        value = actualNote,
                        onValueChange = { actualNote = it },
                        placeholder = "Hasil aktual setelah tayang...",
                        singleLine = false,
                        minLines = 2
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    KontenTextField(
                        value = learningNote,
                        onValueChange = { learningNote = it },
                        placeholder = "Pembelajaran utama untuk konten berikutnya...",
                        singleLine = false,
                        minLines = 2
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))
                val canSave = title.isNotBlank() || hook.isNotBlank() || body.isNotBlank()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (canSave) AppKontenKu else ElevatedSurface)
                        .clickable(enabled = canSave) {
                            val base = initialItem ?: ContentItemEntity()
                            onSave(
                                base.copy(
                                    title = title.trim(),
                                    platform = platform,
                                    format = format,
                                    status = stage.key,
                                    pillar = pillar.trim(),
                                    funnel = funnel.key,
                                    hook = hook.trim(),
                                    body = body.trim(),
                                    cta = cta.trim(),
                                    scheduledDate = scheduledDate.trim(),
                                    targetNote = targetNote.trim(),
                                    actualNote = actualNote.trim(),
                                    learningNote = learningNote.trim()
                                )
                            )
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isEditing) "Simpan Perubahan" else "Simpan Draf Konten",
                        color = if (canSave) Color.White else TextSubtle,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val initDate = runCatching { LocalDate.parse(scheduledDate.trim()) }.getOrDefault(LocalDate.now())
        RemDatePickerDialog(
            initialDate = initDate,
            title = "Pilih Tanggal Tayang",
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                scheduledDate = picked.toString()
                showDatePicker = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemEditorClassificationFields(
    platforms: List<String>,
    platform: String,
    format: String,
    stage: ContentStage,
    funnel: ContentFunnel,
    pillar: String,
    profilePillars: List<String>,
    onSelectPlatform: (String) -> Unit,
    onSelectFormat: (String) -> Unit,
    onSelectStage: (ContentStage) -> Unit,
    onSelectFunnel: (ContentFunnel) -> Unit,
    onPillarChange: (String) -> Unit
) {
    KontenFieldLabel("PLATFORM")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        platforms.forEach { p ->
            KontenSelectChip(
                label = p,
                selected = platform.equals(p, ignoreCase = true),
                onClick = {
                    onSelectPlatform(p)
                }
            )
        }
    }

    Spacer(modifier = Modifier.height(10.dp))
    KontenFieldLabel("FORMAT")
    val formatOptions = KontenKuHelpers.PLATFORM_FORMATS[platform] ?: listOf("Video", "Post")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        formatOptions.forEach { f ->
            KontenSelectChip(
                label = f,
                selected = format.equals(f, ignoreCase = true),
                onClick = { onSelectFormat(f) }
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    KontenFieldLabel("STATUS PRODUKSI")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ContentStage.entries.forEach { st ->
            KontenSelectChip(
                label = st.label,
                selected = stage == st,
                onClick = { onSelectStage(st) }
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    KontenFieldLabel("TUJUAN KONTEN")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ContentFunnel.entries.forEach { fn ->
            KontenSelectChip(
                label = fn.label,
                selected = funnel == fn,
                onClick = { onSelectFunnel(fn) }
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    KontenFieldLabel("PILAR KONTEN")
    KontenTextField(
        value = pillar,
        onValueChange = onPillarChange,
        placeholder = "Mis. Edukasi Praktis"
    )
    if (profilePillars.isNotEmpty()) {
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            profilePillars.forEach { p ->
                KontenSelectChip(
                    label = p,
                    selected = pillar.equals(p, ignoreCase = true),
                    onClick = { onPillarChange(p) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KontenKuBrandIqEditorModal(
    profile: ContentProfileEntity,
    onSuggestPillars: suspend (String) -> Result<List<String>>,
    onSave: (audienceSummary: String, brandTone: String, guardrails: String, pillars: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var audience by remember(profile) { mutableStateOf(profile.audienceSummary) }
    var tone by remember(profile) { mutableStateOf(profile.brandTone) }
    var guardrails by remember(profile) { mutableStateOf(profile.guardrails) }
    var pillars by remember(profile) { mutableStateOf(KontenKuHelpers.decodePillars(profile.pillarsJson)) }
    var newPillarInput by remember { mutableStateOf("") }
    var nicheHint by remember { mutableStateOf("") }
    var suggesting by remember { mutableStateOf(false) }
    var suggestedPillars by remember { mutableStateOf<List<String>>(emptyList()) }
    var suggestError by remember { mutableStateOf<String?>(null) }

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
            ModalHeader(title = "Edit Brand IQ & Pilar", onDismiss = onDismiss)
            Spacer(modifier = Modifier.height(14.dp))

            KontenFieldLabel("RINGKASAN AUDIENS")
            KontenTextField(
                value = audience,
                onValueChange = { audience = it },
                placeholder = "Siapa audiens utamamu? (umur, profesi, masalah utama)",
                singleLine = false,
                minLines = 2
            )

            Spacer(modifier = Modifier.height(12.dp))
            KontenFieldLabel("BRAND TONE & GAYA BAHASA")
            KontenTextField(
                value = tone,
                onValueChange = { tone = it },
                placeholder = "Mis. Santai, langsung ke inti, akrab seperti teman ngopi",
                singleLine = false,
                minLines = 2
            )

            Spacer(modifier = Modifier.height(12.dp))
            KontenFieldLabel("GUARDRAILS / BATASAN")
            KontenTextField(
                value = guardrails,
                onValueChange = { guardrails = it },
                placeholder = "Hal yang wajib dihindari (mis. jangan clickbait murahan, tanpa jargon rumit)",
                singleLine = false,
                minLines = 2
            )

            Spacer(modifier = Modifier.height(12.dp))
            KontenFieldLabel("PILAR KONTEN")
            if (pillars.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    pillars.forEach { p ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(AppKontenKu.copy(alpha = 0.14f))
                                .border(1.dp, AppKontenKu.copy(alpha = 0.35f), RoundedCornerShape(50))
                                .clickable { pillars = pillars.filterNot { it == p } }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(p, color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                            Icon(Icons.Outlined.Close, null, tint = TextMuted, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    KontenTextField(
                        value = newPillarInput,
                        onValueChange = { newPillarInput = it },
                        placeholder = "Tambah pilar manual..."
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (newPillarInput.isNotBlank()) TextPrimary else ElevatedSurface)
                        .clickable(enabled = newPillarInput.isNotBlank()) {
                            val clean = newPillarInput.trim()
                            if (clean.isNotEmpty() && pillars.none { it.equals(clean, ignoreCase = true) }) {
                                pillars = pillars + clean
                            }
                            newPillarInput = ""
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text("Tambah", color = if (newPillarInput.isNotBlank()) DominantBg else TextSubtle, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            KontenFieldLabel("SARANKAN PILAR DENGAN AI")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    KontenTextField(
                        value = nicheHint,
                        onValueChange = { nicheHint = it },
                        placeholder = "Petunjuk niche (opsional)..."
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ElevatedSurface)
                        .border(1.dp, AppKontenKu.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .clickable(enabled = !suggesting) {
                            suggesting = true
                            suggestError = null
                            scope.launch {
                                val res = onSuggestPillars(nicheHint)
                                suggesting = false
                                res.onSuccess { suggestedPillars = it }
                                    .onFailure { suggestError = it.message ?: "Gagal menyarankan pilar." }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = if (suggesting) "..." else "Saran AI",
                        color = AppKontenKu,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (suggestError != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(suggestError.orEmpty(), color = SemanticDanger, fontSize = 11.5.sp)
            }
            if (suggestedPillars.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    suggestedPillars.forEach { sug ->
                        val alreadyAdded = pillars.any { it.equals(sug, ignoreCase = true) }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (alreadyAdded) ElevatedSurface else AppKontenKu.copy(alpha = 0.14f))
                                .border(1.dp, if (alreadyAdded) BorderSubtle else AppKontenKu.copy(alpha = 0.35f), RoundedCornerShape(50))
                                .clickable(enabled = !alreadyAdded) {
                                    pillars = pillars + sug
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (alreadyAdded) "✓ $sug" else "+ $sug",
                                color = if (alreadyAdded) TextMuted else TextPrimary,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppKontenKu)
                    .clickable {
                        onSave(audience.trim(), tone.trim(), guardrails.trim(), pillars)
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Simpan Brand IQ", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun KontenKuPersonaEditorModal(
    initial: ContentPersonaDto?,
    onSave: (ContentPersonaDto) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var ageRange by remember(initial) { mutableStateOf(initial?.ageRange.orEmpty()) }
    var painPointsRaw by remember(initial) {
        mutableStateOf(initial?.painPoints?.joinToString("\n").orEmpty())
    }
    var favoriteWords by remember(initial) { mutableStateOf(initial?.favoriteWords.orEmpty()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderLight, RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            ModalHeader(
                title = if (initial == null) "Tambah Persona Audiens" else "Edit Persona Audiens",
                onDismiss = onDismiss
            )
            Spacer(modifier = Modifier.height(14.dp))

            KontenFieldLabel("NAMA PERSONA")
            KontenTextField(value = name, onValueChange = { name = it }, placeholder = "Mis. Karyawan Baru Melek Finansial")
            Spacer(modifier = Modifier.height(10.dp))

            KontenFieldLabel("RENTANG USIA")
            KontenTextField(value = ageRange, onValueChange = { ageRange = it }, placeholder = "Mis. 22–30 tahun")
            Spacer(modifier = Modifier.height(10.dp))

            KontenFieldLabel("PAIN POINTS (SATU PER BARIS / KOMA)")
            KontenTextField(
                value = painPointsRaw,
                onValueChange = { painPointsRaw = it },
                placeholder = "Gaji numpang lewat\nBingung mulai investasi",
                singleLine = false,
                minLines = 3
            )
            Spacer(modifier = Modifier.height(10.dp))

            KontenFieldLabel("KATA-KATA FAVORIT / GAYA BICARA")
            KontenTextField(
                value = favoriteWords,
                onValueChange = { favoriteWords = it },
                placeholder = "Mis. realistis, anti ribet, langkah kecil",
                singleLine = false,
                minLines = 2
            )

            Spacer(modifier = Modifier.height(16.dp))
            val canSave = name.trim().isNotEmpty()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (canSave) AppKontenKu else ElevatedSurface)
                    .clickable(enabled = canSave) {
                        val pains = painPointsRaw.split('\n', ',')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                        val validId = initial?.id?.trim()?.ifBlank { null } ?: "persona_${System.currentTimeMillis()}"
                        onSave(
                            ContentPersonaDto(
                                id = validId,
                                name = name.trim(),
                                ageRange = ageRange.trim(),
                                painPoints = pains,
                                favoriteWords = favoriteWords.trim()
                            )
                        )
                    }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Simpan Persona", color = if (canSave) Color.White else TextSubtle, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KontenKuCtaEditorModal(
    initial: ContentCtaTemplateDto?,
    onSave: (ContentCtaTemplateDto) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember(initial) { mutableStateOf(initial?.label.orEmpty()) }
    var funnel by remember(initial) { mutableStateOf(ContentFunnel.fromKey(initial?.funnel)) }
    var text by remember(initial) { mutableStateOf(initial?.text.orEmpty()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderLight, RoundedCornerShape(22.dp))
                .padding(20.dp)
        ) {
            ModalHeader(
                title = if (initial == null) "Tambah Template CTA" else "Edit Template CTA",
                onDismiss = onDismiss
            )
            Spacer(modifier = Modifier.height(14.dp))

            KontenFieldLabel("LABEL SINGKAT")
            KontenTextField(value = label, onValueChange = { label = it }, placeholder = "Mis. Save & Share Edukasi")
            Spacer(modifier = Modifier.height(10.dp))

            KontenFieldLabel("TUJUAN KONTEN")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ContentFunnel.entries.forEach { fn ->
                    KontenSelectChip(
                        label = fn.label,
                        selected = funnel == fn,
                        onClick = { funnel = fn }
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            KontenFieldLabel("TEKS CTA SIAP PAKAI")
            KontenTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = "Mis. Simpan postingan ini biar nggak lupa saat eksekusi nanti.",
                singleLine = false,
                minLines = 3
            )

            Spacer(modifier = Modifier.height(16.dp))
            val canSave = label.trim().isNotEmpty() && text.trim().isNotEmpty()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (canSave) AppKontenKu else ElevatedSurface)
                    .clickable(enabled = canSave) {
                        val validId = initial?.id?.trim()?.ifBlank { null } ?: "cta_${System.currentTimeMillis()}"
                        onSave(
                            ContentCtaTemplateDto(
                                id = validId,
                                label = label.trim(),
                                funnel = funnel.key,
                                text = text.trim()
                            )
                        )
                    }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Simpan CTA", color = if (canSave) Color.White else TextSubtle, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KontenKuHookEditorModal(
    initial: ContentHookEntity?,
    presetHookText: String = "",
    onSave: (ContentHookEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var pattern by remember(initial) { mutableStateOf(HookPattern.fromKey(initial?.patternType)) }
    var hookText by remember(initial, presetHookText) {
        mutableStateOf(initial?.hookText?.ifBlank { presetHookText } ?: presetHookText)
    }
    var sourceUrl by remember(initial) { mutableStateOf(initial?.sourceUrl.orEmpty()) }
    var notes by remember(initial) { mutableStateOf(initial?.notes.orEmpty()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderLight, RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            ModalHeader(
                title = if (initial != null && initial.id > 0L) "Edit Hook" else "Simpan ke Bank Hook",
                onDismiss = onDismiss
            )
            Spacer(modifier = Modifier.height(14.dp))

            KontenFieldLabel("POLA HOOK")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HookPattern.entries.forEach { p ->
                    KontenSelectChip(
                        label = p.label,
                        selected = pattern == p,
                        onClick = { pattern = p }
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            KontenFieldLabel("KALIMAT PEMBUKA")
            KontenTextField(
                value = hookText,
                onValueChange = { hookText = it },
                placeholder = "Tulis kalimat hook yang kuat...",
                singleLine = false,
                minLines = 3
            )
            Spacer(modifier = Modifier.height(10.dp))

            KontenFieldLabel("SUMBER URL (OPSIONAL)")
            KontenTextField(value = sourceUrl, onValueChange = { sourceUrl = it }, placeholder = "https://...")
            Spacer(modifier = Modifier.height(10.dp))

            KontenFieldLabel("CATATAN KONTEKS (OPSIONAL)")
            KontenTextField(
                value = notes,
                onValueChange = { notes = it },
                placeholder = "Kenapa hook ini bekerja dengan baik...",
                singleLine = false,
                minLines = 2
            )

            Spacer(modifier = Modifier.height(16.dp))
            val canSave = hookText.trim().isNotEmpty()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (canSave) AppKontenKu else ElevatedSurface)
                    .clickable(enabled = canSave) {
                        val base = initial ?: ContentHookEntity()
                        onSave(
                            base.copy(
                                patternType = pattern.key,
                                hookText = hookText.trim(),
                                sourceUrl = sourceUrl.trim(),
                                notes = notes.trim()
                            )
                        )
                    }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Simpan Hook", color = if (canSave) Color.White else TextSubtle, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun KontenKuLearningEditorModal(
    item: ContentItemEntity,
    onSave: (ContentItemEntity) -> Unit,
    onEvaluateInChat: (ContentItemEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var targetNote by remember(item) { mutableStateOf(item.targetNote) }
    var actualNote by remember(item) { mutableStateOf(item.actualNote) }
    var learningNote by remember(item) { mutableStateOf(item.learningNote) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderLight, RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            ModalHeader(
                title = "Catatan Hasil Konten",
                subtitle = item.title.ifBlank { "${item.platform} · ${item.format}" },
                onDismiss = onDismiss
            )
            Spacer(modifier = Modifier.height(14.dp))

            KontenFieldLabel("TARGET AWAL")
            KontenTextField(value = targetNote, onValueChange = { targetNote = it }, placeholder = "Mis. 10k views, 200 save")
            Spacer(modifier = Modifier.height(10.dp))

            KontenFieldLabel("HASIL AKTUAL")
            KontenTextField(
                value = actualNote,
                onValueChange = { actualNote = it },
                placeholder = "Angka atau respons audiens yang terjadi...",
                singleLine = false,
                minLines = 2
            )
            Spacer(modifier = Modifier.height(10.dp))

            KontenFieldLabel("PEMBELAJARAN / INSIGHT")
            KontenTextField(
                value = learningNote,
                onValueChange = { learningNote = it },
                placeholder = "Apa yang bikin berhasil atau perlu diubah?",
                singleLine = false,
                minLines = 3
            )

            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(ElevatedSurface)
                        .border(1.dp, BorderLight, RoundedCornerShape(11.dp))
                        .clickable {
                            val updated = item.copy(
                                targetNote = targetNote.trim(),
                                actualNote = actualNote.trim(),
                                learningNote = learningNote.trim()
                            )
                            onEvaluateInChat(updated)
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Outlined.ChatBubbleOutline, null, tint = AppKontenKu, modifier = Modifier.size(14.dp))
                        Text("Evaluasi di Chat", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(AppKontenKu)
                        .clickable {
                            onSave(
                                item.copy(
                                    targetNote = targetNote.trim(),
                                    actualNote = actualNote.trim(),
                                    learningNote = learningNote.trim()
                                )
                            )
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Simpan Catatan", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun KontenKuReviewEditorModal(
    onSave: (ContentReviewEntryDto) -> Unit,
    onDismiss: () -> Unit
) {
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var summary by remember { mutableStateOf("") }
    var keptRaw by remember { mutableStateOf("") }
    var stoppedRaw by remember { mutableStateOf("") }
    var iterateRaw by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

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
            ModalHeader(title = "Catat Review Mingguan", onDismiss = onDismiss)
            Spacer(modifier = Modifier.height(14.dp))

            KontenFieldLabel("TANGGAL REVIEW")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ElevatedSurface)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                    .clickable { showDatePicker = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.CalendarToday, null, tint = AppKontenKu, modifier = Modifier.size(16.dp))
                Text("${formatKontenShortDate(date)} ($date)", color = TextPrimary, fontSize = 12.5.sp)
            }

            Spacer(modifier = Modifier.height(10.dp))
            KontenFieldLabel("RINGKASAN MINGGU INI")
            KontenTextField(
                value = summary,
                onValueChange = { summary = it },
                placeholder = "Pola utama yang terlihat dari konten minggu ini...",
                singleLine = false,
                minLines = 2
            )

            Spacer(modifier = Modifier.height(10.dp))
            KontenFieldLabel("DIPERTAHANKAN (SATU PER BARIS)")
            KontenTextField(
                value = keptRaw,
                onValueChange = { keptRaw = it },
                placeholder = "Hook storytelling\nCarousel tips praktis",
                singleLine = false,
                minLines = 2
            )

            Spacer(modifier = Modifier.height(10.dp))
            KontenFieldLabel("DIHENTIKAN (SATU PER BARIS)")
            KontenTextField(
                value = stoppedRaw,
                onValueChange = { stoppedRaw = it },
                placeholder = "Format terlalu panjang tanpa hook",
                singleLine = false,
                minLines = 2
            )

            Spacer(modifier = Modifier.height(10.dp))
            KontenFieldLabel("DIEKSPERIMENKAN (SATU PER BARIS)")
            KontenTextField(
                value = iterateRaw,
                onValueChange = { iterateRaw = it },
                placeholder = "Uji hook contrarian 2x minggu depan",
                singleLine = false,
                minLines = 2
            )

            Spacer(modifier = Modifier.height(16.dp))
            val canSave = summary.trim().isNotEmpty() || keptRaw.trim().isNotEmpty() ||
                stoppedRaw.trim().isNotEmpty() || iterateRaw.trim().isNotEmpty()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (canSave) AppKontenKu else ElevatedSurface)
                    .clickable(enabled = canSave) {
                        fun splitLines(raw: String) = raw.split('\n', ';')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                        onSave(
                            ContentReviewEntryDto(
                                date = date.trim().ifBlank { LocalDate.now().toString() },
                                kept = splitLines(keptRaw),
                                stopped = splitLines(stoppedRaw),
                                iterate = splitLines(iterateRaw),
                                summary = summary.trim()
                            )
                        )
                    }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Simpan Review", color = if (canSave) Color.White else TextSubtle, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showDatePicker) {
        val initDate = runCatching { LocalDate.parse(date) }.getOrDefault(LocalDate.now())
        RemDatePickerDialog(
            initialDate = initDate,
            title = "Tanggal Review",
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                date = picked.toString()
                showDatePicker = false
            }
        )
    }
}

@Composable
internal fun KontenKuPickForDayModal(
    targetDate: String,
    unscheduledItems: List<ContentItemEntity>,
    onAssignExisting: (ContentItemEntity) -> Unit,
    onCreateNewForDate: () -> Unit,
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
                title = "Jadwalkan untuk ${formatKontenShortDate(targetDate)}",
                subtitle = targetDate,
                onDismiss = onDismiss
            )
            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(AppKontenKu)
                    .clickable(onClick = onCreateNewForDate)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("+ Buat Draf Baru di Tanggal Ini", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }

            if (unscheduledItems.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                KontenFieldLabel("PILIH DARI DRAF BELUM TERJADWAL")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    unscheduledItems.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElevatedSurface)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                .clickable { onAssignExisting(item) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title.ifBlank { "(Tanpa judul)" }, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${item.platform} · ${ContentStage.fromKey(item.status).label} · ${ContentFunnel.fromKey(item.funnel).label}", color = TextMuted, fontSize = 11.sp)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pilih", color = AppKontenKu, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun KontenKuConfirmDialog(
    title: String,
    subtitle: String,
    confirmLabel: String = "Hapus",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderLight, RoundedCornerShape(20.dp))
                .padding(20.dp)
        ) {
            Text(title, color = TextPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Text(subtitle, color = TextMuted, fontSize = 12.5.sp, lineHeight = 18.sp)
            Spacer(modifier = Modifier.height(18.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, BorderLight, RoundedCornerShape(10.dp))
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Batal", color = TextMuted, fontSize = 13.sp)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SemanticDanger)
                        .clickable(onClick = onConfirm)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(confirmLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun ModalHeader(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontFamily = UiSans, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, fontFamily = UiSans, color = TextMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(ElevatedSurface)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Close, "Tutup", tint = TextMuted, modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
internal fun KontenFieldLabel(text: String) {
    Text(
        text = text,
        fontFamily = UiSans,
        color = TextMuted,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.5.sp,
        modifier = Modifier.padding(bottom = 5.dp)
    )
}

@Composable
internal fun KontenSelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) AppKontenKu.copy(alpha = 0.16f) else ElevatedSurface)
            .border(1.dp, if (selected) AppKontenKu else BorderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontFamily = UiSans,
            color = if (selected) AppKontenKu else TextMuted,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
internal fun KontenTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean = true,
    minLines: Int = 1
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ElevatedSurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (value.isEmpty()) {
            Text(placeholder, fontFamily = UiSans, fontSize = 13.sp, color = TextSubtle)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            textStyle = TextStyle(fontFamily = UiSans, fontSize = 13.sp, color = TextPrimary),
            cursorBrush = SolidColor(AppKontenKu),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun KontenKuEditorOverlays(
    profile: ContentProfileEntity,
    pillars: List<String>,
    personas: List<ContentPersonaDto>,
    ctas: List<ContentCtaTemplateDto>,
    hooks: List<ContentHookEntity>,
    reviews: List<ContentReviewEntryDto>,
    actions: KontenKuActions,
    profileName: String,
    voiceAutoSendEnabled: Boolean,
    onToggleVoiceAutoSend: (Boolean) -> Unit,
    showItemEditor: Boolean,
    editingItem: ContentItemEntity?,
    editorPresetDate: String,
    onDismissItemEditor: () -> Unit,
    showBrandIqEditor: Boolean,
    onSuggestPillars: suspend (String) -> Result<List<String>>,
    onDismissBrandIq: () -> Unit,
    showPersonaEditor: Boolean,
    editingPersona: ContentPersonaDto?,
    onDismissPersona: () -> Unit,
    showCtaEditor: Boolean,
    editingCta: ContentCtaTemplateDto?,
    onDismissCta: () -> Unit,
    showHookEditor: Boolean,
    editingHook: ContentHookEntity?,
    presetHookText: String,
    onDismissHook: () -> Unit,
    learningEditorTarget: ContentItemEntity?,
    onDismissLearning: () -> Unit,
    showReviewEditor: Boolean,
    onDismissReview: () -> Unit,
    deleteItemTarget: ContentItemEntity?,
    onDismissDeleteItem: () -> Unit,
    deleteHookTarget: ContentHookEntity?,
    onDismissDeleteHook: () -> Unit,
    showVoiceDialog: Boolean,
    onDismissVoice: () -> Unit,
    onVoiceSpoken: (String) -> Unit,
    onFallbackSystemVoice: () -> Unit,
    onToastSuccess: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    if (showItemEditor) {
        KontenKuItemEditorModal(
            initialItem = editingItem,
            presetScheduledDate = editorPresetDate,
            profilePillars = pillars,
            ctaTemplates = ctas,
            hooks = hooks,
            onDismiss = onDismissItemEditor,
            onSave = { item ->
                onDismissItemEditor()
                scope.launch {
                    actions.onSaveItem(item)
                    onToastSuccess("Draf konten tersimpan")
                }
            }
        )
    }

    if (showBrandIqEditor) {
        KontenKuBrandIqEditorModal(
            profile = profile,
            onSuggestPillars = onSuggestPillars,
            onSave = { aud, tone, guard, nextPillars ->
                onDismissBrandIq()
                scope.launch {
                    actions.onSaveProfile(
                        profile.copy(
                            audienceSummary = aud,
                            brandTone = tone,
                            guardrails = guard,
                            pillarsJson = KontenKuHelpers.encodePillars(nextPillars)
                        )
                    )
                    onToastSuccess("Brand IQ diperbarui")
                }
            },
            onDismiss = { onDismissBrandIq() }
        )
    }

    if (showPersonaEditor) {
        KontenKuPersonaEditorModal(
            initial = editingPersona,
            onSave = { dto ->
                onDismissPersona()
                val exists = personas.any { it.id == dto.id }
                val next = if (exists) personas.map { if (it.id == dto.id) dto else it } else personas + dto
                                scope.launch {
                    actions.onSaveProfile(profile.copy(personasJson = KontenKuHelpers.encodePersonas(next)))
                    onToastSuccess("Persona disimpan")
                }
            },
            onDismiss = onDismissPersona
        )
    }

    if (showCtaEditor) {
        KontenKuCtaEditorModal(
            initial = editingCta,
            onSave = { dto ->
                onDismissCta()
                val exists = ctas.any { it.id == dto.id }
                val next = if (exists) ctas.map { if (it.id == dto.id) dto else it } else ctas + dto
                                scope.launch {
                    actions.onSaveProfile(profile.copy(ctaTemplatesJson = KontenKuHelpers.encodeCtas(next)))
                    onToastSuccess("Template CTA disimpan")
                }
            },
            onDismiss = onDismissCta
        )
    }

    if (showHookEditor) {
        KontenKuHookEditorModal(
            initial = editingHook,
            presetHookText = presetHookText,
            onSave = { hookEntity ->
                onDismissHook()
                scope.launch {
                    actions.onSaveHook(hookEntity)
                    onToastSuccess("Hook tersimpan")
                }
            },
            onDismiss = onDismissHook
        )
    }

    val activeLearning = learningEditorTarget
    if (activeLearning != null) {
        KontenKuLearningEditorModal(
            item = activeLearning,
            onSave = { updated ->
                onDismissLearning()
                scope.launch {
                    actions.onSaveItem(updated)
                    onToastSuccess("Catatan hasil disimpan")
                }
            },
            onEvaluateInChat = { updated ->
                onDismissLearning()
                scope.launch {
                    actions.onSaveItem(updated)
                    onToastSuccess("Catatan hasil disimpan")
                    actions.onStartHandoff(updated, true)
                }
            },
            onDismiss = { onDismissLearning() }
        )
    }

    if (showReviewEditor) {
        KontenKuReviewEditorModal(
            onSave = { entry ->
                onDismissReview()
                scope.launch {
                    actions.onSaveProfile(profile.copy(reviewsJson = KontenKuHelpers.encodeReviews(reviews + entry)))
                    onToastSuccess("Review mingguan disimpan")
                }
            },
            onDismiss = { onDismissReview() }
        )
    }

    val delItem = deleteItemTarget
    if (delItem != null) {
        KontenKuConfirmDialog(
            title = "Hapus Draf Konten?",
            subtitle = "“${delItem.title.ifBlank { delItem.platform }}” akan dihapus permanen.",
            onConfirm = {
                onDismissDeleteItem()
                scope.launch {
                    actions.onDeleteItem(delItem.id)
                    onToastSuccess("Konten dihapus")
                }
            },
            onDismiss = { onDismissDeleteItem() }
        )
    }

    val delHook = deleteHookTarget
    if (delHook != null) {
        KontenKuConfirmDialog(
            title = "Hapus Hook?",
            subtitle = "Hook “${delHook.hookText.take(60)}” akan dihapus dari Bank Hook.",
            onConfirm = {
                onDismissDeleteHook()
                scope.launch {
                    actions.onDeleteHook(delHook.id)
                    onToastSuccess("Hook dihapus")
                }
            },
            onDismiss = { onDismissDeleteHook() }
        )
    }

    if (showVoiceDialog) {
        RemVoiceInputDialog(
            profileName = profileName,
            autoSendEnabled = voiceAutoSendEnabled,
            onToggleAutoSend = onToggleVoiceAutoSend,
            onDismiss = { onDismissVoice() },
            onResult = { spoken ->
                onDismissVoice()
                onVoiceSpoken(spoken)
            },
            onAutoSendResult = { spoken ->
                onDismissVoice()
                onVoiceSpoken(spoken)
            },
            onFallbackSystemVoice = {
                onDismissVoice()
                onFallbackSystemVoice()
            }
        )
    }
}
