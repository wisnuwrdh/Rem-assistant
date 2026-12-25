package com.ecosystemku.assistant.ui.apps.dailyos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.DailyOsHabitEntity
import com.ecosystemku.assistant.data.network.DailyOsParsedTodoDto
import com.ecosystemku.assistant.data.network.DailyOsRekomTodoDto
import com.ecosystemku.assistant.ui.theme.UiSans

@Composable
internal fun AiTabContent(
    pal: DailyOsThemePalette,
    activeHabits: List<DailyOsHabitEntity>,
    today: String,
    coachLoading: Boolean,
    coachText: String?,
    coachError: String?,
    onRefreshCoach: () -> Unit,
    smartInput: String,
    onSmartInputChange: (String) -> Unit,
    parseLoading: Boolean,
    parsedPreview: List<DailyOsParsedTodoDto>?,
    parseError: String?,
    onParseSmart: () -> Unit,
    onConfirmParsed: (List<DailyOsParsedTodoDto>) -> Unit,
    rekomLoading: Boolean,
    rekomPreview: List<DailyOsRekomTodoDto>?,
    rekomError: String?,
    onRequestRekom: () -> Unit,
    onDismissRekomItem: (Int) -> Unit,
    onConfirmRekom: (List<DailyOsRekomTodoDto>) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AiCoachCard(
                pal = pal,
                activeHabits = activeHabits,
                today = today,
                coachLoading = coachLoading,
                coachText = coachText,
                coachError = coachError,
                onRefreshCoach = onRefreshCoach
            )
        }
        item {
            SmartTodoCard(
                pal = pal,
                smartInput = smartInput,
                onSmartInputChange = onSmartInputChange,
                parseLoading = parseLoading,
                parsedPreview = parsedPreview,
                parseError = parseError,
                onParseSmart = onParseSmart,
                onConfirmParsed = onConfirmParsed,
                rekomLoading = rekomLoading,
                rekomPreview = rekomPreview,
                rekomError = rekomError,
                onRequestRekom = onRequestRekom,
                onDismissRekomItem = onDismissRekomItem,
                onConfirmRekom = onConfirmRekom
            )
        }
    }
}

@Composable
private fun AiCoachCard(
    pal: DailyOsThemePalette,
    activeHabits: List<DailyOsHabitEntity>,
    today: String,
    coachLoading: Boolean,
    coachText: String?,
    coachError: String?,
    onRefreshCoach: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(pal.surface)
            .border(1.dp, pal.border, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column {
            Text("AI Coach", fontFamily = UiSans, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
            Text("Briefing harian berdasarkan progres habit, to-do & fokus IdeKu.", fontFamily = UiSans, fontSize = 12.sp, color = pal.text2)
        }

        // Today's Habit Preview Rows
        if (activeHabits.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(pal.surface2)
                    .border(1.dp, pal.border, RoundedCornerShape(9.dp))
            ) {
                activeHabits.forEachIndexed { idx, h ->
                    val scheduled = DailyOsHelpers.isHabitScheduled(h, today)
                    val subs = DailyOsHelpers.parseSubTasks(h.subTasksJson)
                    val tc = if (subs.isNotEmpty()) subs.size else 1
                    val done = DailyOsHelpers.parseHistory(h.historyJson)[today].orEmpty().size
                    val streak = DailyOsHelpers.calculateHabitStreak(h, today)
                    val statusText = when {
                        !scheduled -> "—"
                        done >= tc -> "Done"
                        done > 0 -> "$done/$tc"
                        else -> "Belum"
                    }
                    val statusColor = when {
                        !scheduled -> pal.text3
                        done >= tc -> pal.aiAccent
                        else -> pal.text2
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = h.name,
                            fontFamily = UiSans,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = pal.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (streak > 0) {
                                Text("${streak}h", fontFamily = UiSans, fontSize = 11.sp, color = pal.soon)
                            }
                            Text(statusText, fontFamily = UiSans, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = statusColor)
                        }
                    }
                    if (idx < activeHabits.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = pal.border)
                    }
                }
            }
        }

        // Coach Green Box
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(pal.aiBg)
                .border(1.dp, pal.aiBorder, RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AI COACH BRIEFING",
                    fontFamily = UiSans,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = pal.aiAccent,
                    letterSpacing = 0.7.sp
                )
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !coachLoading, onClick = onRefreshCoach),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", tint = pal.aiAccent, modifier = Modifier.size(16.dp))
                }
            }

            when {
                coachLoading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = pal.aiAccent)
                    Text("Menganalisis data...", fontFamily = UiSans, fontSize = 12.5.sp, color = pal.aiAccent)
                }
                coachError != null -> Text("Gagal memuat briefing: $coachError", fontFamily = UiSans, fontSize = 12.5.sp, color = pal.urgent)
                coachText != null -> Text(coachText, fontFamily = UiSans, fontSize = 13.sp, lineHeight = 20.sp, color = pal.text)
                else -> Text("Ketuk refresh untuk meminta briefing dari AI Coach.", fontFamily = UiSans, fontSize = 12.5.sp, color = pal.text2)
            }
        }
    }
}

@Composable
private fun SmartTodoCard(
    pal: DailyOsThemePalette,
    smartInput: String,
    onSmartInputChange: (String) -> Unit,
    parseLoading: Boolean,
    parsedPreview: List<DailyOsParsedTodoDto>?,
    parseError: String?,
    onParseSmart: () -> Unit,
    onConfirmParsed: (List<DailyOsParsedTodoDto>) -> Unit,
    rekomLoading: Boolean,
    rekomPreview: List<DailyOsRekomTodoDto>?,
    rekomError: String?,
    onRequestRekom: () -> Unit,
    onDismissRekomItem: (Int) -> Unit,
    onConfirmRekom: (List<DailyOsRekomTodoDto>) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(pal.surface)
            .border(1.dp, pal.border, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column {
            Text("Smart To-Do", fontFamily = UiSans, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
            Text("Tulis natural — AI ekstrak menjadi daftar task lengkap.", fontFamily = UiSans, fontSize = 12.sp, color = pal.text2)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(pal.surface2)
                .border(1.dp, pal.border, RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            if (smartInput.isEmpty()) {
                Text(
                    text = "Contoh: besok kerjakan laporan bulanan urgent sama beli kopi...",
                    fontFamily = UiSans,
                    fontSize = 13.sp,
                    color = pal.text3
                )
            }
            BasicTextField(
                value = smartInput,
                onValueChange = onSmartInputChange,
                textStyle = TextStyle(fontFamily = UiSans, fontSize = 13.sp, lineHeight = 19.sp, color = pal.text),
                cursorBrush = SolidColor(pal.accent),
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(pal.accent)
                    .clickable(enabled = !parseLoading, onClick = onParseSmart)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                if (parseLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = pal.accentFg)
                } else {
                    Text("Parse dengan AI", fontFamily = UiSans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = pal.accentFg)
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(pal.surface2)
                    .border(1.dp, pal.border, RoundedCornerShape(10.dp))
                    .clickable(enabled = !rekomLoading, onClick = onRequestRekom)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                if (rekomLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = pal.text)
                } else {
                    Text("Rekomendasi AI", fontFamily = UiSans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
                }
            }
        }

        if (parseError != null) {
            Text("Gagal memproses input: $parseError", fontFamily = UiSans, fontSize = 12.sp, color = pal.urgent)
        }
        if (rekomError != null) {
            Text("Gagal membuat rekomendasi: $rekomError", fontFamily = UiSans, fontSize = 12.sp, color = pal.urgent)
        }

        // Parse Preview
        parsedPreview?.let { list ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(pal.surface2)
                    .border(1.dp, pal.border, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Ditemukan ${list.size} task:", fontFamily = UiSans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = pal.text2)
                list.forEach { t ->
                    val (pLbl, pCol) = when (t.priority) {
                        "urgent" -> "Hari Ini" to pal.urgent
                        "soon" -> "Minggu Ini" to pal.soon
                        else -> "Nanti" to pal.normal
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(pal.surface)
                            .border(1.dp, pal.border, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(t.judul, fontFamily = UiSans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(pLbl, fontFamily = UiSans, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = pCol)
                            if (!t.deadline.isNullOrBlank()) {
                                Text(t.deadline, fontFamily = UiSans, fontSize = 10.5.sp, color = pal.text2)
                            }
                        }
                        if (t.subtasks.isNotEmpty()) {
                            Text("Subtasks: ${t.subtasks.joinToString(", ")}", fontFamily = UiSans, fontSize = 11.sp, color = pal.text2)
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(pal.accent)
                        .clickable { onConfirmParsed(list) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+ Tambahkan ${list.size} Task ke To-Do", fontFamily = UiSans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = pal.accentFg)
                }
            }
        }

        // Rekomendasi Preview
        rekomPreview?.let { list ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(pal.surface2)
                    .border(1.dp, pal.border, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("${list.size} Rekomendasi To-Do:", fontFamily = UiSans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = pal.text2)
                list.forEachIndexed { idx, r ->
                    val (pLbl, pCol) = when (r.priority) {
                        "urgent" -> "Hari Ini" to pal.urgent
                        "soon" -> "Minggu Ini" to pal.soon
                        else -> "Nanti" to pal.normal
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(pal.surface)
                            .border(1.dp, pal.border, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(r.judul, fontFamily = UiSans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(pLbl, fontFamily = UiSans, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = pCol)
                                if (!r.deadline.isNullOrBlank()) {
                                    Text(r.deadline, fontFamily = UiSans, fontSize = 10.5.sp, color = pal.text2)
                                }
                            }
                            if (!r.alasan.isNullOrBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = pal.text2,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(r.alasan, fontFamily = UiSans, fontSize = 11.sp, color = pal.text2)
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(pal.surface2)
                                .clickable { onDismissRekomItem(idx) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "Hapus item", tint = pal.text3, modifier = Modifier.size(13.dp))
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(pal.accent)
                        .clickable { onConfirmRekom(list) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+ Tambahkan ${list.size} Rekomendasi ke To-Do", fontFamily = UiSans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = pal.accentFg)
                }
            }
        }
    }
}
