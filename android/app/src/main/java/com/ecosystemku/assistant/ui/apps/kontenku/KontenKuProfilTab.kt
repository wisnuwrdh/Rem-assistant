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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.ContentHookEntity
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.ui.theme.AppKontenKu
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.SemanticSuccess
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfilCatatanTabContent(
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


        item {
            BankHookSectionCard(
                hooks = uiState.hooks,
                filteredHooks = filteredHooks,
                hookPatternFilter = hookPatternFilter,
                onHookPatternFilterChange = onHookPatternFilterChange,
                onAddHook = onAddHook,
                onRecordVoiceHook = onRecordVoiceHook,
                onHookToDraft = onHookToDraft,
                onEditHook = onEditHook,
                onDeleteHook = onDeleteHook
            )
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
private fun BankHookSectionCard(
    hooks: List<ContentHookEntity>,
    filteredHooks: List<ContentHookEntity>,
    hookPatternFilter: HookPattern?,
    onHookPatternFilterChange: (HookPattern?) -> Unit,
    onAddHook: () -> Unit,
    onRecordVoiceHook: () -> Unit,
    onHookToDraft: (ContentHookEntity) -> Unit,
    onEditHook: (ContentHookEntity) -> Unit,
    onDeleteHook: (ContentHookEntity) -> Unit
) {
    SectionCard(
        title = "BANK HOOK (${hooks.size})",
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
