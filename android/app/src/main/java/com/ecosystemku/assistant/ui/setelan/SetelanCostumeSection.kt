package com.ecosystemku.assistant.ui.setelan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ecosystemku.assistant.live2d.CostumeOption
import com.ecosystemku.assistant.live2d.CostumeStore
import com.ecosystemku.assistant.ui.components.RemAlertDialog
import com.ecosystemku.assistant.ui.components.RemAlertTone
import com.ecosystemku.assistant.ui.components.RemInputDialog
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.UiSans
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatCostumeSizeMb(bytes: Long): String {
    if (bytes <= 0L) return "0,0 MB"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale("in", "ID"), "%.1f MB", mb)
}

@Composable
internal fun CostumeSelectorSection(
    activeCostumeId: String,
    costumes: List<CostumeOption>,
    isImporting: Boolean,
    onSelectCostume: (String) -> Unit,
    onImportClick: () -> Unit,
    onOpenManage: () -> Unit
) {
    val customCostumes = remember(costumes) { costumes.filter { !it.isBuiltIn } }
    val totalCustomBytes = remember(customCostumes) { customCostumes.sumOf { it.sizeBytes.coerceAtLeast(0L) } }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Kostum Rem",
                    fontFamily = UiSans,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
                Text(
                    text = "Model Live2D",
                    fontFamily = UiSans,
                    fontSize = 11.sp,
                    color = TextMuted
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(AccentBlue.copy(alpha = 0.14f))
                    .border(1.dp, AccentBlue.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .clickable(enabled = !isImporting, onClick = onImportClick)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 1.8.dp,
                            color = AccentBlue
                        )
                        Text(
                            text = "Mengimpor...",
                            fontFamily = UiSans,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AccentBlue
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = AccentBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Impor ZIP",
                            fontFamily = UiSans,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AccentBlue
                        )
                    }
                }
            }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 2.dp)
        ) {
            items(costumes, key = { it.id }) { option ->
                val active = option.id == activeCostumeId
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (active) AccentBlue else ElevatedSurface)
                        .border(
                            width = 1.dp,
                            color = if (active) AccentBlue else BorderSubtle,
                            shape = RoundedCornerShape(11.dp)
                        )
                        .clickable { onSelectCostume(option.id) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = option.displayName,
                        fontFamily = UiSans,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) DominantBg else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (customCostumes.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${customCostumes.size} kostum impor • ${formatCostumeSizeMb(totalCustomBytes)}",
                    fontFamily = UiSans,
                    fontSize = 11.sp,
                    color = TextMuted
                )
                Text(
                    text = "Kelola",
                    fontFamily = UiSans,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AccentBlue,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onOpenManage)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
internal fun ManageCostumesDialog(
    costumes: List<CostumeOption>,
    activeCostumeId: String,
    describingCostumeId: String? = null,
    onRenameCostume: (String, String) -> Unit,
    onUpdateCostumeDescription: (String, String) -> Unit = { _, _ -> },
    onAnalyzeCostume: (String) -> Unit = {},
    onDeleteCostume: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val customCostumes = remember(costumes) { costumes.filter { !it.isBuiltIn } }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale("in", "ID")) }

    var pendingRename by remember { mutableStateOf<CostumeOption?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var pendingEditDesc by remember { mutableStateOf<CostumeOption?>(null) }
    var descInput by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<CostumeOption?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderLight, RoundedCornerShape(20.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kelola Kostum Impor",
                        fontFamily = UiSans,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Maid & Swimsuit adalah kostum bawaan.",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        color = TextMuted
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ElevatedSurface)
                        .border(1.dp, BorderSubtle, CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Tutup",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

            if (customCostumes.isEmpty()) {
                Text(
                    text = "Belum ada kostum impor.",
                    fontFamily = UiSans,
                    fontSize = 12.5.sp,
                    color = TextMuted,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(customCostumes, key = { it.id }) { option ->
                        val isActive = option.id == activeCostumeId
                        val isAnalyzingThis = describingCostumeId == option.id
                        val analyzeEnabled = describingCostumeId == null
                        val dateLabel = if (option.importedAtMs > 0L) dateFmt.format(Date(option.importedAtMs)) else "-"
                        val hasDesc = option.description.isNotBlank()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ElevatedSurface)
                                .border(
                                    1.dp,
                                    if (isActive) AccentBlue.copy(alpha = 0.5f) else BorderSubtle,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isActive) "${option.displayName} (Aktif)" else option.displayName,
                                        fontFamily = UiSans,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatCostumeSizeMb(option.sizeBytes)} • $dateLabel",
                                        fontFamily = UiSans,
                                        fontSize = 11.5.sp,
                                        color = TextMuted
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SecondarySurface)
                                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                        .clickable {
                                            renameInput = option.displayName
                                            pendingRename = option
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Ganti nama ${option.displayName}",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SemanticDanger.copy(alpha = 0.12f))
                                        .border(1.dp, SemanticDanger.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                        .clickable { pendingDelete = option },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Hapus ${option.displayName}",
                                        tint = SemanticDanger,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }

                            Text(
                                text = if (hasDesc) option.description else "Belum ada deskripsi visual.",
                                fontFamily = UiSans,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                fontStyle = if (hasDesc) FontStyle.Normal else FontStyle.Italic,
                                color = TextMuted,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SecondarySurface)
                                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                        .clickable(enabled = analyzeEnabled) { onAnalyzeCostume(option.id) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isAnalyzingThis) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(13.dp),
                                                strokeWidth = 1.8.dp,
                                                color = AccentBlue
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.Refresh,
                                                contentDescription = null,
                                                tint = if (analyzeEnabled) AccentBlue else TextMuted,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Text(
                                            text = if (isAnalyzingThis) "Menganalisis..." else "Analisis AI",
                                            fontFamily = UiSans,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (analyzeEnabled || isAnalyzingThis) AccentBlue else TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SecondarySurface)
                                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                        .clickable {
                                            descInput = option.description
                                            pendingEditDesc = option
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (hasDesc) "Edit deskripsi" else "Tulis deskripsi",
                                        fontFamily = UiSans,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRename?.let { target ->
        RemInputDialog(
            subtitle = "Ganti Nama Kostum",
            value = renameInput,
            onValueChange = { renameInput = it },
            placeholder = "Nama kostum (maks 40 karakter)",
            maxLength = 40,
            confirmText = "Simpan",
            confirmEnabled = renameInput.trim().isNotEmpty(),
            onConfirm = {
                onRenameCostume(target.id, renameInput)
                pendingRename = null
            },
            onDismiss = { pendingRename = null }
        )
    }

    pendingEditDesc?.let { target ->
        RemInputDialog(
            subtitle = "Deskripsi Kostum",
            helperText = "Dipakai Rem agar tahu detail pakaian \"${target.displayName}\".",
            value = descInput,
            onValueChange = { descInput = it },
            placeholder = "Contoh: Gaun putih berenda dengan pita biru muda",
            maxLength = CostumeStore.MAX_DESCRIPTION_LEN,
            singleLine = false,
            confirmText = "Simpan",
            confirmEnabled = true,
            destructiveActionText = if (target.description.isNotBlank()) "Hapus" else null,
            onDestructiveAction = {
                onUpdateCostumeDescription(target.id, "")
                pendingEditDesc = null
            },
            onConfirm = {
                onUpdateCostumeDescription(target.id, descInput)
                pendingEditDesc = null
            },
            onDismiss = { pendingEditDesc = null }
        )
    }

    pendingDelete?.let { target ->
        val extraNote = if (target.id == activeCostumeId) {
            " Kostum aktif akan kembali ke Maid."
        } else {
            ""
        }
        RemAlertDialog(
            title = "Hapus \"${target.displayName}\"?",
            description = "File kostum (${formatCostumeSizeMb(target.sizeBytes)}) akan dihapus dari perangkat.$extraNote",
            confirmText = "Hapus",
            tone = RemAlertTone.DANGER,
            onConfirm = {
                onDeleteCostume(target.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}
