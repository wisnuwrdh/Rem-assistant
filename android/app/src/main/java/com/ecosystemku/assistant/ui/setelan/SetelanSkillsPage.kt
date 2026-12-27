package com.ecosystemku.assistant.ui.setelan

import android.net.Uri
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ecosystemku.assistant.data.local.SkillReferenceOrigin
import com.ecosystemku.assistant.data.local.SkillSourceType
import com.ecosystemku.assistant.data.skills.MarkdownImportCandidate
import com.ecosystemku.assistant.data.skills.RemSkillSelector
import com.ecosystemku.assistant.data.skills.SkillReferenceFileUiItem
import com.ecosystemku.assistant.data.skills.SkillUiItem
import com.ecosystemku.assistant.ui.components.RemAlertDialog
import com.ecosystemku.assistant.ui.components.RemAlertTone
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.AppCuciMoney
import com.ecosystemku.assistant.ui.theme.AppIdeKu
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.EditorialSerif
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.SemanticSuccess
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetelanSkillsDialogsHost(
    skills: List<SkillUiItem>,
    referencesBySkillId: Map<String, List<SkillReferenceFileUiItem>>,
    pendingImportCandidate: MarkdownImportCandidate?,
    editingSkillTarget: SkillUiItem?,
    showCreateManualDialog: Boolean,
    onDismissImportCandidate: () -> Unit,
    onConfirmImportAsNewSkill: (MarkdownImportCandidate) -> Unit,
    onConfirmImportReferenceToSkill: (skillId: String, candidate: MarkdownImportCandidate) -> Unit,
    onDismissCreateManual: () -> Unit,
    onSaveSkill: (slug: String?, title: String, description: String, triggersRaw: String, modules: List<String>, body: String, negativeTriggersRaw: String) -> Unit,
    onDismissEditingSkill: () -> Unit,
    onForkSkillToInternal: (String) -> Unit,
    onDeleteInternalSkill: (String) -> Unit,
    onSaveReferenceFile: (skillId: String, fileName: String, content: String) -> Unit,
    onDeleteReferenceFile: (skillId: String, fileName: String) -> Unit,
    onPickReferenceForSkill: (skillId: String) -> Unit
) {
    pendingImportCandidate?.let { candidate ->
        if (candidate.looksLikeSkillDefinition) {
            RemAlertDialog(
                title = "Impor SKILL.md",
                description = "File '${candidate.fileName}' berisi definisi skill (${candidate.parsed.name}). Impor sebagai skill internal baru?",
                confirmText = "Impor Skill",
                dismissText = "Batal",
                tone = RemAlertTone.INFO,
                onConfirm = {
                    onConfirmImportAsNewSkill(candidate)
                    onDismissImportCandidate()
                },
                onDismiss = onDismissImportCandidate
            )
        } else {
            ImportReferenceTargetDialog(
                candidate = candidate,
                skills = skills.filter { !it.isExclusive },
                onPickTargetSkill = { targetId ->
                    onConfirmImportReferenceToSkill(targetId, candidate)
                    onDismissImportCandidate()
                },
                onCreateSkillFromNote = {
                    onConfirmImportAsNewSkill(candidate)
                    onDismissImportCandidate()
                },
                onDismiss = onDismissImportCandidate
            )
        }
    }

    if (showCreateManualDialog) {
        SkillEditorDialog(
            existingSkill = null,
            references = emptyList(),
            onSaveSkill = { slug, title, desc, triggers, modules, body, negTriggers ->
                onSaveSkill(slug, title, desc, triggers, modules, body, negTriggers)
                onDismissCreateManual()
            },
            onForkToInternal = {},
            onDeleteSkill = {},
            onSaveReference = { _, _ -> },
            onDeleteReference = {},
            onImportReferenceFile = {},
            onDismiss = onDismissCreateManual
        )
    }

    editingSkillTarget?.let { liveTarget ->
        val freshSkill = skills.firstOrNull { it.id == liveTarget.id } ?: liveTarget
        val refs = referencesBySkillId[freshSkill.id].orEmpty()
        SkillEditorDialog(
            existingSkill = freshSkill,
            references = refs,
            onSaveSkill = { slug, title, desc, triggers, modules, body, negTriggers ->
                onSaveSkill(slug, title, desc, triggers, modules, body, negTriggers)
                onDismissEditingSkill()
            },
            onForkToInternal = {
                onForkSkillToInternal(freshSkill.id)
                onDismissEditingSkill()
            },
            onDeleteSkill = {
                onDeleteInternalSkill(freshSkill.id)
                onDismissEditingSkill()
            },
            onSaveReference = { fname, content ->
                onSaveReferenceFile(freshSkill.id, fname, content)
            },
            onDeleteReference = { fname ->
                onDeleteReferenceFile(freshSkill.id, fname)
            },
            onImportReferenceFile = {
                onPickReferenceForSkill(freshSkill.id)
            },
            onDismiss = onDismissEditingSkill
        )
    }
}

fun LazyListScope.setelanSkillsItems(
    skillsEnabled: Boolean,
    skills: List<SkillUiItem>,
    linkedFolderName: String?,
    lastSyncLabel: String,
    isSyncingSkills: Boolean,
    onToggleSkillsEnabled: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    onSyncNow: () -> Unit,
    onUnlinkFolder: () -> Unit,
    onStartSkillCreatorWithRem: () -> Unit,
    onOpenCreateManual: () -> Unit,
    onOpenImportMarkdown: () -> Unit,
    onToggleSingleSkill: (String, Boolean) -> Unit,
    onOpenSkillDetail: (SkillUiItem) -> Unit
) {
    item {
        SkillSectionCard(
            title = "KEAHLIAN ADAPTIF (SKILLS)",
            badgeText = if (skillsEnabled) "Aktif" else null
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleSkillsEnabled(!skillsEnabled) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Aktifkan Keahlian & Referensi",
                        fontFamily = UiSans,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Muat SKILL.md & cuplikan referensi lokal relevan hanya saat topik cocok",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        color = TextMuted
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                SkillSwitchPill(checked = skillsEnabled)
            }
        }
    }

    item {
        SkillSectionCard(
            title = "FOLDER SKILL DI HP (SAF)",
            trailing = if (isSyncingSkills) "Menyinkronkan…" else lastSyncLabel
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (linkedFolderName != null) {
                        "Terhubung ke folder: $linkedFolderName (sinkronisasi baca otomatis & inkremental)"
                    } else {
                        "Pilih satu folder utama di HP berisi sub-folder skill (SKILL.md + references/*.md). Tidak perlu ZIP."
                    },
                    fontFamily = UiSans,
                    fontSize = 12.sp,
                    color = TextMuted
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SkillActionChip(
                        icon = Icons.Outlined.FolderOpen,
                        label = if (linkedFolderName != null) "Ganti Folder" else "Pilih Folder HP",
                        tint = AccentBlue,
                        modifier = Modifier.weight(1f),
                        onClick = onPickFolder
                    )
                    if (linkedFolderName != null) {
                        SkillActionChip(
                            icon = Icons.Outlined.Refresh,
                            label = if (isSyncingSkills) "Sync…" else "Sinkronkan",
                            tint = SemanticSuccess,
                            modifier = Modifier.weight(1f),
                            onClick = { if (!isSyncingSkills) onSyncNow() }
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElevatedSurface)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                .clickable(enabled = !isSyncingSkills) { onUnlinkFolder() }
                                .padding(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Putuskan folder",
                                tint = SemanticDanger,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    item {
        SkillSectionCard(title = "BUAT & IMPOR SATUAN") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentBlue.copy(alpha = 0.14f))
                        .border(1.dp, AccentBlue.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .clickable { onStartSkillCreatorWithRem() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = AccentBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "+ Buat Skill dengan Rem",
                            fontFamily = UiSans,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Wawancara singkat 2-3 putaran berbasis Otak Digital & otomatis terindeks",
                            fontFamily = UiSans,
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SkillActionChip(
                        icon = Icons.Outlined.Add,
                        label = "+ Buat Manual",
                        tint = TextPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenCreateManual
                    )
                    SkillActionChip(
                        icon = Icons.Outlined.UploadFile,
                        label = "Impor .md",
                        tint = AppIdeKu,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenImportMarkdown
                    )
                }
            }
        }
    }

    item {
        val activeCount = skills.count { it.enabled }
        SkillSectionCard(
            title = "DAFTAR KEAHLIAN TERPASANG",
            trailing = "$activeCount/${skills.size} aktif"
        ) {
            if (skills.isEmpty()) {
                Text(
                    text = "Belum ada skill terpasang.",
                    fontFamily = UiSans,
                    fontSize = 12.sp,
                    color = TextMuted
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    skills.forEachIndexed { idx, skill ->
                        if (idx > 0) {
                            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
                        }
                        SkillListRow(
                            skill = skill,
                            onToggle = { onToggleSingleSkill(skill.id, !skill.enabled) },
                            onClick = { onOpenSkillDetail(skill) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillListRow(
    skill: SkillUiItem,
    onToggle: () -> Unit,
    onClick: () -> Unit
) {
    val (sourceLabel, sourceColor) = when (skill.sourceType) {
        SkillSourceType.BUILTIN -> {
            if (skill.isExclusive) "Bawaan · Eksklusif" to AppIdeKu
            else "Bawaan" to AccentBlue
        }
        SkillSourceType.EXTERNAL_SAF -> "Folder HP" to AppCuciMoney
        else -> "Buatan Sendiri" to SemanticSuccess
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = skill.title,
                    fontFamily = UiSans,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(sourceColor.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = sourceLabel,
                        fontFamily = UiSans,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = sourceColor
                    )
                }
            }
            if (skill.description.isNotBlank()) {
                Text(
                    text = skill.description,
                    fontFamily = UiSans,
                    fontSize = 11.sp,
                    color = TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val metaLine = buildString {
                if (skill.refFileCount > 0) {
                    append("${skill.refFileCount} file referensi (${skill.refChunkCount} bagian)")
                } else {
                    append("Belum ada referensi")
                }
                if (skill.modules.isNotEmpty()) {
                    append(" • Modul: ${skill.modules.joinToString(", ")}")
                }
            }
            Text(
                text = metaLine,
                fontFamily = UiSans,
                fontSize = 10.5.sp,
                color = TextSubtle
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.clickable { onToggle() }) {
            SkillSwitchPill(checked = skill.enabled)
        }
    }
}

@Composable
private fun ImportReferenceTargetDialog(
    candidate: MarkdownImportCandidate,
    skills: List<SkillUiItem>,
    onPickTargetSkill: (String) -> Unit,
    onCreateSkillFromNote: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(18.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderLight, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Pasang Referensi ke Skill Mana?",
                fontFamily = EditorialSerif,
                fontSize = 18.sp,
                color = TextPrimary
            )
            Text(
                text = "File '${candidate.fileName}' tidak memiliki frontmatter SKILL.md. Pilih skill tujuan agar pencariannya tetap terarah & hemat token:",
                fontFamily = UiSans,
                fontSize = 12.sp,
                color = TextMuted
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                skills.forEach { sk ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElevatedSurface)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                            .clickable { onPickTargetSkill(sk.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = sk.title,
                            fontFamily = UiSans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                        Text(
                            text = "${sk.refFileCount} ref",
                            fontFamily = UiSans,
                            fontSize = 11.sp,
                            color = TextSubtle
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Buat Skill Baru",
                    fontFamily = UiSans,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AccentBlue,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onCreateSkillFromNote() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
                Text(
                    text = "Batal",
                    fontFamily = UiSans,
                    fontSize = 12.5.sp,
                    color = TextMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onDismiss() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkillEditorDialog(
    existingSkill: SkillUiItem?,
    references: List<SkillReferenceFileUiItem>,
    onSaveSkill: (slug: String?, title: String, description: String, triggersRaw: String, modules: List<String>, body: String, negativeTriggersRaw: String) -> Unit,
    onForkToInternal: () -> Unit,
    onDeleteSkill: () -> Unit,
    onSaveReference: (fileName: String, content: String) -> Unit,
    onDeleteReference: (fileName: String) -> Unit,
    onImportReferenceFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val isEditableSkill = existingSkill == null || existingSkill.sourceType == SkillSourceType.INTERNAL
    var activeTab by remember { mutableStateOf(0) } // 0 = Instruksi, 1 = Referensi
    var titleInput by remember(existingSkill?.id) { mutableStateOf(existingSkill?.title ?: "") }
    var descInput by remember(existingSkill?.id) { mutableStateOf(existingSkill?.description ?: "") }
    var triggersInput by remember(existingSkill?.id) {
        mutableStateOf(existingSkill?.triggers?.joinToString(", ") ?: "")
    }
    var negativeTriggersInput by remember(existingSkill?.id) {
        mutableStateOf(existingSkill?.negativeTriggers?.joinToString(", ") ?: "")
    }
    var selectedModules by remember(existingSkill?.id) {
        mutableStateOf(existingSkill?.modules?.toSet() ?: emptySet())
    }
    var bodyInput by remember(existingSkill?.id) { mutableStateOf(existingSkill?.body ?: "") }

    var editingRefName by remember { mutableStateOf<String?>(null) }
    var editingRefContent by remember { mutableStateOf("") }
    var showRefEditor by remember { mutableStateOf(false) }

    val availableModules = listOf("kronik", "linkku", "cuci", "ideku", "dailyos", "kg", "device", "none")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderLight, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = existingSkill?.title ?: "Buat Skill Baru",
                    fontFamily = EditorialSerif,
                    fontSize = 18.sp,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (existingSkill != null && existingSkill.sourceType == SkillSourceType.INTERNAL) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Hapus Skill",
                        tint = SemanticDanger,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { onDeleteSkill() }
                    )
                }
            }

            if (existingSkill != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Instruksi (SKILL.md)", "Referensi (${references.size})").forEachIndexed { idx, label ->
                        val selected = activeTab == idx
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) AccentBlue.copy(alpha = 0.16f) else ElevatedSurface)
                                .border(1.dp, if (selected) AccentBlue else BorderSubtle, RoundedCornerShape(10.dp))
                                .clickable { activeTab = idx }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = label,
                                fontFamily = UiSans,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (selected) AccentBlue else TextMuted
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeTab == 0 || existingSkill == null) {
                    if (!isEditableSkill && existingSkill != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElevatedSurface)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Instruksi ${if (existingSkill.sourceType == SkillSourceType.BUILTIN) "bawaan" else "folder HP"} bersifat baca-saja.",
                                fontFamily = UiSans,
                                fontSize = 11.5.sp,
                                color = TextMuted,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Duplikasi ke Internal",
                                fontFamily = UiSans,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentBlue,
                                modifier = Modifier.clickable { onForkToInternal() }
                            )
                        }
                    }

                    SkillFieldInput(
                        label = "Judul Skill",
                        value = titleInput,
                        onValueChange = { if (isEditableSkill) titleInput = it },
                        placeholder = "mis. Copywriting Penawaran",
                        readOnly = !isEditableSkill,
                        singleLine = true
                    )
                    SkillFieldInput(
                        label = "Deskripsi Singkat",
                        value = descInput,
                        onValueChange = { if (isEditableSkill) descInput = it },
                        placeholder = "Kapan skill ini digunakan...",
                        readOnly = !isEditableSkill,
                        singleLine = true
                    )
                    SkillFieldInput(
                        label = "Kata Pemicu (pisah koma)",
                        value = triggersInput,
                        onValueChange = { if (isEditableSkill) triggersInput = it },
                        placeholder = "copywriting, landing page, headline",
                        readOnly = !isEditableSkill,
                        singleLine = true
                    )
                    SkillFieldInput(
                        label = "Kata Pengecualian (opsional, pisah koma)",
                        value = negativeTriggersInput,
                        onValueChange = { if (isEditableSkill) negativeTriggersInput = it },
                        placeholder = "berita saham, catat saja, obrolan santai",
                        readOnly = !isEditableSkill,
                        singleLine = true
                    )

                    Text(
                        text = "Modul Terkait (modul lain dipangkas saat skill aktif)",
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableModules.forEach { mod ->
                            val picked = mod in selectedModules
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (picked) AccentBlue.copy(alpha = 0.16f) else ElevatedSurface)
                                    .border(1.dp, if (picked) AccentBlue else BorderSubtle, RoundedCornerShape(8.dp))
                                    .clickable(enabled = isEditableSkill) {
                                        selectedModules = if (mod == "none") {
                                            if (picked) emptySet() else setOf("none")
                                        } else {
                                            val withoutNone = selectedModules - "none"
                                            if (picked) withoutNone - mod else withoutNone + mod
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = mod,
                                    fontFamily = UiSans,
                                    fontSize = 11.sp,
                                    color = if (picked) AccentBlue else TextMuted
                                )
                            }
                        }
                    }

                    SkillFieldInput(
                        label = "Instruksi (Markdown)",
                        value = bodyInput,
                        onValueChange = { if (isEditableSkill) bodyInput = it },
                        placeholder = "# Peran\nJelaskan aturan main & format output...",
                        readOnly = !isEditableSkill,
                        singleLine = false,
                        minHeightDp = 150
                    )
                    val maxBodyChars = RemSkillSelector.DEFAULT_MAX_TOTAL_CHARS
                    val halfBodyChars = maxBodyChars / 2
                    val trimmedBodyLen = bodyInput.trim().length
                    val sizeHint = when {
                        trimmedBodyLen > maxBodyChars -> "$trimmedBodyLen / $maxBodyChars kar • Melebihi batas prompt, bagian bawah akan terpotong. Pindahkan materi detail ke tab Referensi."
                        trimmedBodyLen > halfBodyChars -> "$trimmedBodyLen / $maxBodyChars kar • Ringkas jika aktif sendirian; bisa terpotong bila 2 skill aktif sekaligus. Detail panjang sebaiknya taruh di tab Referensi."
                        else -> "$trimmedBodyLen / $maxBodyChars kar • Ukuran ideal (materi panjang bisa ditaruh di tab Referensi)."
                    }
                    Text(
                        text = sizeHint,
                        fontFamily = UiSans,
                        fontSize = 10.5.sp,
                        color = if (trimmedBodyLen > maxBodyChars) SemanticDanger else TextSubtle
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SkillActionChip(
                            icon = Icons.Outlined.Add,
                            label = "+ Tulis Catatan",
                            tint = AccentBlue,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                editingRefName = "catatan-baru.md"
                                editingRefContent = "## Topik Utama\n\n"
                                showRefEditor = true
                            }
                        )
                        SkillActionChip(
                            icon = Icons.Outlined.UploadFile,
                            label = "Impor .md",
                            tint = AppIdeKu,
                            modifier = Modifier.weight(1f),
                            onClick = onImportReferenceFile
                        )
                    }

                    if (references.isEmpty()) {
                        Text(
                            text = "Belum ada file referensi di skill ini.",
                            fontFamily = UiSans,
                            fontSize = 12.sp,
                            color = TextMuted
                        )
                    } else {
                        references.forEach { ref ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ElevatedSurface)
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                    .clickable {
                                        editingRefName = ref.fileName
                                        editingRefContent = ref.content
                                        showRefEditor = true
                                    }
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ref.fileName,
                                        fontFamily = UiSans,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "${ref.chunkCount} bagian • ${if (ref.sourceOrigin == SkillReferenceOrigin.INTERNAL) "Internal" else "Folder HP"}",
                                        fontFamily = UiSans,
                                        fontSize = 10.5.sp,
                                        color = TextSubtle
                                    )
                                }
                                if (ref.sourceOrigin == SkillReferenceOrigin.INTERNAL) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Hapus referensi",
                                        tint = SemanticDanger,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable { onDeleteReference(ref.fileName) }
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Lihat / salin",
                                        tint = TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tutup",
                    fontFamily = UiSans,
                    fontSize = 13.sp,
                    color = TextMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onDismiss() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
                if (isEditableSkill && (activeTab == 0 || existingSkill == null)) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(AccentBlue)
                            .clickable {
                                if (titleInput.isNotBlank() && bodyInput.isNotBlank()) {
                                    onSaveSkill(
                                        existingSkill?.id,
                                        titleInput.trim(),
                                        descInput.trim(),
                                        triggersInput,
                                        selectedModules.toList(),
                                        bodyInput.trim(),
                                        negativeTriggersInput.trim()
                                    )
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Simpan Skill",
                            fontFamily = UiSans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DominantBg
                        )
                    }
                }
            }
        }
    }

    if (showRefEditor && editingRefName != null) {
        var nameInput by remember(editingRefName) { mutableStateOf(editingRefName ?: "referensi.md") }
        var contentInput by remember(editingRefContent) { mutableStateOf(editingRefContent) }
        Dialog(
            onDismissRequest = { showRefEditor = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(SecondarySurface)
                    .border(1.dp, BorderLight, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Editor Referensi Markdown",
                    fontFamily = EditorialSerif,
                    fontSize = 17.sp,
                    color = TextPrimary
                )
                SkillFieldInput(
                    label = "Nama File (.md)",
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    placeholder = "catatan.md",
                    readOnly = false,
                    singleLine = true
                )
                SkillFieldInput(
                    label = "Isi Referensi (pecah per # / ##)",
                    value = contentInput,
                    onValueChange = { contentInput = it },
                    placeholder = "## Sub-bagian\nIsi ringkasan...",
                    readOnly = false,
                    singleLine = false,
                    minHeightDp = 180
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "Batal",
                        fontFamily = UiSans,
                        fontSize = 12.5.sp,
                        color = TextMuted,
                        modifier = Modifier
                            .clickable { showRefEditor = false }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(AccentBlue)
                            .clickable {
                                if (nameInput.isNotBlank() && contentInput.isNotBlank()) {
                                    onSaveReference(nameInput.trim(), contentInput.trim())
                                    showRefEditor = false
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Simpan & Indeks",
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DominantBg
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillFieldInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    readOnly: Boolean,
    singleLine: Boolean,
    minHeightDp: Int = 40
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            fontFamily = UiSans,
            fontSize = 11.sp,
            color = TextMuted
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeightDp.dp, max = 220.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ElevatedSurface)
                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    fontFamily = UiSans,
                    fontSize = 12.5.sp,
                    color = TextSubtle
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                readOnly = readOnly,
                singleLine = singleLine,
                textStyle = TextStyle(
                    fontFamily = UiSans,
                    fontSize = 12.5.sp,
                    color = TextPrimary
                ),
                cursorBrush = SolidColor(AccentBlue),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SkillActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(ElevatedSurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontFamily = UiSans,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SkillSectionCard(
    title: String,
    trailing: String? = null,
    badgeText: String? = null,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontFamily = UiSans,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.9.sp,
                color = TextMuted,
                modifier = Modifier.weight(1f)
            )
            if (trailing != null) {
                Text(
                    text = trailing,
                    fontFamily = UiSans,
                    fontSize = 11.sp,
                    color = TextSubtle,
                    maxLines = 1
                )
            }
            if (badgeText != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(SemanticSuccess.copy(alpha = 0.1f))
                        .border(1.dp, SemanticSuccess.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(SemanticSuccess))
                    Text(
                        text = badgeText,
                        fontFamily = UiSans,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = SemanticSuccess
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SkillSwitchPill(checked: Boolean) {
    Box(
        modifier = Modifier
            .width(42.dp)
            .height(24.dp)
            .clip(RoundedCornerShape(50))
            .background(if (checked) AccentBlue else ElevatedSurface)
            .border(1.dp, if (checked) AccentBlue else BorderLight, RoundedCornerShape(50))
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(if (checked) DominantBg else TextMuted)
        )
    }
}
