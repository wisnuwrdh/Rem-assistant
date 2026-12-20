package com.ecosystemku.assistant.ui.setelan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.cloud.CloudBackupUiState
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.AppCuciMoney
import com.ecosystemku.assistant.ui.theme.AppDailyOs
import com.ecosystemku.assistant.ui.theme.AppIdeKu
import com.ecosystemku.assistant.ui.theme.AppKronik
import com.ecosystemku.assistant.ui.theme.AppLinkKu
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SemanticSuccess
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.UiSans

/**
 * Konten sub-halaman Setelan -> Backup & Data (Export/Import ZIP v3,
 * Google Drive Cloud Backup, dan reset database per modul atau total).
 */
internal fun LazyListScope.setelanBackupDataItems(
    lastBackupLabel: String,
    cloudState: CloudBackupUiState,
    includeCostumesInManualBackup: Boolean = true,
    customCostumeCount: Int = 0,
    customCostumeBytes: Long = 0L,
    onSetIncludeCostumesInManualBackup: (Boolean) -> Unit = {},
    onExportZipClick: () -> Unit,
    onOpenImportDialog: () -> Unit,
    onOpenCloudBackup: () -> Unit,
    onRequestResetTarget: (String) -> Unit
) {
    // 3. Backup & Restore
    item(key = "backup_data_main") {
        SettingsSection(title = "BACKUP & RESTORE", trailing = "Format ZIP v3") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = TextMuted)) { append("Backup terakhir: ") }
                            withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.Medium)) {
                                append(lastBackupLabel)
                            }
                        },
                        fontFamily = UiSans,
                        fontSize = 12.sp
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ElevatedSurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                        .clickable { onSetIncludeCostumesInManualBackup(!includeCostumesInManualBackup) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Sertakan Kostum di Backup ZIP",
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                        Text(
                            text = if (customCostumeCount > 0) {
                                "$customCostumeCount kostum impor • ${formatCostumeSizeMb(customCostumeBytes)}"
                            } else {
                                "Belum ada kostum impor"
                            },
                            fontFamily = UiSans,
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 42.dp, height = 24.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (includeCostumesInManualBackup) AccentBlue else DominantBg)
                            .border(
                                1.dp,
                                if (includeCostumesInManualBackup) AccentBlue else BorderSubtle,
                                RoundedCornerShape(50)
                            )
                            .padding(3.dp),
                        contentAlignment = if (includeCostumesInManualBackup) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(if (includeCostumesInManualBackup) DominantBg else TextMuted)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentBlue)
                        .clickable(onClick = onExportZipClick)
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            tint = DominantBg,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Export ZIP Sekarang",
                            fontFamily = UiSans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DominantBg
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ElevatedSurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenImportDialog)
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Upload,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Import File ZIP (Merge / Replace)",
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SemanticWarning.copy(alpha = 0.1f))
                        .border(1.dp, SemanticWarning.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = SemanticWarning,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Ekspor & impor tautan privat LinkKu memerlukan PIN 4-digit untuk enkripsi AES-GCM.",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = SemanticWarning.copy(alpha = 0.95f)
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ElevatedSurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenCloudBackup)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (cloudState.connected) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = if (cloudState.connected) SemanticSuccess else TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Cloud Backup (Google Drive)",
                                fontFamily = UiSans,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                            val cloudSub = when {
                                cloudState.isSyncing -> "Menyinkronkan…"
                                cloudState.connected -> {
                                    val autoTag = when (cloudState.autoSchedule) {
                                        "daily" -> "Auto Harian"
                                        "weekly" -> "Auto Mingguan"
                                        else -> "Manual"
                                    }
                                    "$autoTag • ${cloudState.lastBackupLabel}"
                                }
                                else -> "Ketuk untuk hubungkan Google Drive"
                            }
                            Text(
                                text = cloudSub,
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NestedPill {
                            Text(
                                text = if (cloudState.connected) "Terhubung" else "Atur",
                                fontFamily = UiSans,
                                fontSize = 10.5.sp,
                                color = if (cloudState.connected) SemanticSuccess else AccentBlue
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = "Buka Cloud Backup",
                            tint = TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    // 6. Data per App
    item(key = "backup_data_reset") {
        val appDataRows = listOf(
            "Daily OS" to AppDailyOs,
            "IdeKu" to AppIdeKu,
            "Kronik" to AppKronik,
            "CuciMoney+" to AppCuciMoney,
            "LinkKu" to AppLinkKu,
            "Asisten" to AccentBlue
        )

        SettingsSection(title = "DATA PER APP", trailing = "Database SQLite") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                appDataRows.forEachIndexed { idx, (name, dotColor) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = name,
                                fontFamily = UiSans,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(ElevatedSurface)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                                .clickable { onRequestResetTarget(name) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Reset",
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = AccentBlue
                            )
                        }
                    }
                    if (idx < appDataRows.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SemanticDanger.copy(alpha = 0.08f))
                        .border(1.dp, SemanticDanger.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .clickable { onRequestResetTarget("ALL") }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = SemanticDanger,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Hapus Semua Data",
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SemanticDanger
                        )
                    }
                }
            }
        }
    }
}
