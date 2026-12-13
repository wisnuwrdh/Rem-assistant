package com.ecosystemku.assistant.ui.setelan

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Psychology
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.ConversationSummaryEntity
import com.ecosystemku.assistant.data.local.UserMemoryEntity
import com.ecosystemku.assistant.data.network.MemoryProfileData
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Konten sub-halaman Setelan -> Memori & Otak Digital (Knowledge Graph,
 * ringkasan profil memori, fakta personal, refleksi mingguan, dan toggle skills).
 */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.setelanMemoriKgItems(
    profileName: String,
    memories: List<UserMemoryEntity>,
    summaries: List<ConversationSummaryEntity>,
    memoryProfile: MemoryProfileData,
    isSynthesizingMemoryProfile: Boolean,
    autoLearnMemory: Boolean,
    isLearningMemory: Boolean,
    kgNodeCount: Int,
    kgEdgeCount: Int,
    kgMicroQuestionsEnabled: Boolean,
    skillsEnabled: Boolean,
    kgWeeklyReflectionEnabled: Boolean,
    kgWeeklyReflectionDay: Int,
    kgWeeklyReflectionTime: String,
    onToggleAutoLearn: (Boolean) -> Unit,
    onOpenMemoryProfile: () -> Unit,
    onOpenKnowledgeGraph: () -> Unit,
    onToggleKgMicroQuestions: (Boolean) -> Unit,
    onToggleSkillsEnabled: (Boolean) -> Unit,
    onToggleKgWeeklyReflection: (Boolean) -> Unit,
    onSetKgWeeklyReflectionSchedule: (Int, String) -> Unit,
    onPickTime: (current: String, subtitle: String, onPicked: (String) -> Unit) -> Unit,
    onAddManualMemory: (category: String, label: String, value: String) -> Unit,
    onOpenMemoryManager: () -> Unit
) {
    item(key = "memori_kg_main") {
        var selectedCategory by remember { mutableStateOf("preferensi") }
        var labelInput by remember { mutableStateOf("") }
        var valueInput by remember { mutableStateOf("") }
        val categories = remember {
            listOf("identitas", "preferensi", "kebiasaan", "tujuan", "catatan")
        }

        SettingsSection(
            title = "MEMORI AI & PERSONALISASI",
            trailing = if (isLearningMemory) "Menganalisis…" else "${memories.size} fakta • ${summaries.size} rangkuman",
            badgeText = if (autoLearnMemory) "Aktif" else null
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MemoryToggleRow(
                    title = "Belajar dari Percakapan",
                    subtitle = "Ekstrak fakta personal & rangkuman sesi ke SQLite",
                    checked = autoLearnMemory,
                    leadingIcon = Icons.Outlined.Psychology,
                    fontWeight = FontWeight.Medium,
                    onClick = { onToggleAutoLearn(!autoLearnMemory) }
                )

                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                val profileStatusSub = when {
                    isSynthesizingMemoryProfile -> "Membuat ringkasan…"
                    memoryProfile.sections.isNotEmpty() -> {
                        val stamp = if (memoryProfile.updatedAt > 0L) {
                            SimpleDateFormat("dd MMM, HH:mm", Locale("in", "ID"))
                                .format(Date(memoryProfile.updatedAt))
                        } else ""
                        val manualTag = if (memoryProfile.manuallyEdited) " • Manual" else ""
                        "${memoryProfile.sections.size} bagian" +
                            (if (stamp.isNotEmpty()) " • $stamp" else "") +
                            manualTag
                    }
                    else -> "Lihat profil naratif yang diingat Rem"
                }
                MemoryNavigationCard(
                    title = "Ringkasan Memori",
                    subtitle = profileStatusSub,
                    contentDescription = "Buka Ringkasan Memori",
                    borderColor = BorderSubtle,
                    chevronTint = TextMuted,
                    onClick = onOpenMemoryProfile
                )

                MemoryNavigationCard(
                    title = "Peta Otak Digital (Knowledge Graph)",
                    subtitle = if (kgNodeCount > 0 || kgEdgeCount > 0) {
                        "$kgNodeCount simpul • $kgEdgeCount sinapsis"
                    } else {
                        "Peta kebiasaan, prinsip, pola pikir & tujuan"
                    },
                    contentDescription = "Buka Peta Otak Digital",
                    borderColor = AccentBlue.copy(alpha = 0.28f),
                    chevronTint = AccentBlue,
                    onClick = onOpenKnowledgeGraph
                )

                MemoryToggleRow(
                    title = "Pertanyaan Refleksi Ringan",
                    subtitle = "Sesekali ajukan 1 pertanyaan ringan untuk memperkaya Otak Digital",
                    checked = kgMicroQuestionsEnabled,
                    leadingIcon = null,
                    fontWeight = FontWeight.Medium,
                    onClick = { onToggleKgMicroQuestions(!kgMicroQuestionsEnabled) }
                )

                MemoryToggleRow(
                    title = "Mode Keahlian Adaptif (Skills)",
                    subtitle = "Muat panduan keuangan, refleksi, ide, & review hanya saat relevan",
                    checked = skillsEnabled,
                    leadingIcon = null,
                    fontWeight = FontWeight.Medium,
                    onClick = { onToggleSkillsEnabled(!skillsEnabled) }
                )

                MemoryToggleRow(
                    title = "Check-In Refleksi Mingguan",
                    subtitle = "Notifikasi mingguan untuk Sesi Kenali Aku terjadwal",
                    checked = kgWeeklyReflectionEnabled,
                    leadingIcon = null,
                    fontWeight = FontWeight.Medium,
                    onClick = { onToggleKgWeeklyReflection(!kgWeeklyReflectionEnabled) }
                )

                if (kgWeeklyReflectionEnabled) {
                    val weeklyDays = remember {
                        listOf(
                            Calendar.SUNDAY to "Min",
                            Calendar.MONDAY to "Sen",
                            Calendar.WEDNESDAY to "Rab",
                            Calendar.FRIDAY to "Jum",
                            Calendar.SATURDAY to "Sab"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            weeklyDays.forEach { (dayConst, shortLabel) ->
                                val active = dayConst == kgWeeklyReflectionDay
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) AccentBlue.copy(alpha = 0.2f) else ElevatedSurface)
                                        .border(
                                            1.dp,
                                            if (active) AccentBlue.copy(alpha = 0.6f) else BorderSubtle,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            onSetKgWeeklyReflectionSchedule(dayConst, kgWeeklyReflectionTime)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = shortLabel,
                                        fontFamily = UiSans,
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) AccentBlue else TextMuted
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ElevatedSurface)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                                .clickable {
                                    onPickTime(
                                        kgWeeklyReflectionTime,
                                        "Rem akan mengundang $profileName refleksi mingguan"
                                    ) { formatted ->
                                        onSetKgWeeklyReflectionSchedule(kgWeeklyReflectionDay, formatted)
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = kgWeeklyReflectionTime,
                                fontFamily = UiSans,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentBlue
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                Text(
                    text = "Tambah Fakta Manual",
                    fontFamily = UiSans,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        val active = cat == selectedCategory
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) AccentBlue.copy(alpha = 0.2f) else ElevatedSurface)
                                .border(
                                    1.dp,
                                    if (active) AccentBlue.copy(alpha = 0.55f) else BorderSubtle,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { selectedCategory = cat }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = cat.replaceFirstChar { it.uppercase() },
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) AccentBlue else TextMuted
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
                            .weight(0.38f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElevatedSurface)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        if (labelInput.isEmpty()) {
                            Text(
                                text = "Label (mis. kopi)",
                                fontFamily = UiSans,
                                fontSize = 11.5.sp,
                                color = TextSubtle,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = labelInput,
                            onValueChange = { labelInput = it },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = UiSans, fontSize = 12.sp, color = TextPrimary),
                            cursorBrush = SolidColor(AccentBlue),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(0.62f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElevatedSurface)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        if (valueInput.isEmpty()) {
                            Text(
                                text = "Nilai (mis. Americano tanpa gula)",
                                fontFamily = UiSans,
                                fontSize = 11.5.sp,
                                color = TextSubtle,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = valueInput,
                            onValueChange = { valueInput = it },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = UiSans, fontSize = 12.sp, color = TextPrimary),
                            cursorBrush = SolidColor(AccentBlue),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (valueInput.isNotBlank()) AccentBlue else ElevatedSurface)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                            .clickable(enabled = valueInput.isNotBlank()) {
                                onAddManualMemory(selectedCategory, labelInput, valueInput)
                                labelInput = ""
                                valueInput = ""
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Simpan Fakta",
                            tint = if (valueInput.isNotBlank()) DominantBg else TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                val memoryManagerSub = if (memories.isEmpty() && summaries.isEmpty()) {
                    "Belum ada fakta personal atau rangkuman sesi"
                } else {
                    "${memories.size} fakta personal • ${summaries.size} rangkuman sesi"
                }
                MemoryNavigationCard(
                    title = "Kelola Fakta & Rangkuman",
                    subtitle = memoryManagerSub,
                    contentDescription = "Buka Kelola Fakta & Rangkuman",
                    borderColor = BorderSubtle,
                    chevronTint = TextMuted,
                    onClick = onOpenMemoryManager
                )
            }
        }
    }
}

@Composable
private fun MemoryToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    leadingIcon: ImageVector?,
    fontWeight: FontWeight,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = AccentBlue,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    fontFamily = UiSans,
                    fontSize = 13.sp,
                    fontWeight = fontWeight,
                    color = TextPrimary
                )
                Text(
                    text = subtitle,
                    fontFamily = UiSans,
                    fontSize = 11.sp,
                    color = TextMuted
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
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
}

@Composable
private fun MemoryNavigationCard(
    title: String,
    subtitle: String,
    contentDescription: String,
    borderColor: Color,
    chevronTint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ElevatedSurface)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = UiSans,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                fontFamily = UiSans,
                fontSize = 11.sp,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = contentDescription,
            tint = chevronTint,
            modifier = Modifier.size(18.dp)
        )
    }
}
