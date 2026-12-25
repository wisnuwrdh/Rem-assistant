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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.DailyOsHabitEntity
import com.ecosystemku.assistant.ui.theme.UiSans

@Composable
internal fun HabitTabContent(
    pal: DailyOsThemePalette,
    habits: List<DailyOsHabitEntity>,
    totalXp: Int,
    level: Int,
    xpFill: Float,
    today: String,
    onToggleCheck: (String, String) -> Unit,
    onToggleCollapse: (String) -> Unit,
    onEditHabit: (DailyOsHabitEntity) -> Unit,
    onMoveHabit: (String, Int) -> Unit,
    onDeleteHabit: (DailyOsHabitEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(pal.xpBg)
                    .border(1.dp, pal.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Consistency XP · Lvl $level",
                        fontFamily = UiSans,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = pal.text
                    )
                    Text(
                        text = "$totalXp pts",
                        fontFamily = UiSans,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = pal.text2
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(pal.border)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(xpFill.coerceIn(0f, 1f))
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(pal.xp)
                    )
                }
            }
        }

        if (habits.isEmpty()) {
            item {
                DailyOsEmptyState(
                    pal = pal,
                    title = "Belum ada habit.",
                    subtitle = "Tap + untuk mulai."
                )
            }
        } else {
            items(habits, key = { it.id }) { habit ->
                HabitCard(
                    pal = pal,
                    habit = habit,
                    today = today,
                    onToggleCheck = onToggleCheck,
                    onToggleCollapse = onToggleCollapse,
                    onEdit = { onEditHabit(habit) },
                    onMoveUp = { onMoveHabit(habit.id, -1) },
                    onMoveDown = { onMoveHabit(habit.id, 1) },
                    onDelete = { onDeleteHabit(habit) }
                )
            }
        }
    }
}

@Composable
private fun HabitCard(
    pal: DailyOsThemePalette,
    habit: DailyOsHabitEntity,
    today: String,
    onToggleCheck: (String, String) -> Unit,
    onToggleCollapse: (String) -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val scheduled = DailyOsHelpers.isHabitScheduled(habit, today)
    val subTasks = remember(habit.subTasksJson) { DailyOsHelpers.parseSubTasks(habit.subTasksJson) }
    val history = remember(habit.historyJson) { DailyOsHelpers.parseHistory(habit.historyJson) }
    val todayLogs = history[today].orEmpty().map { it.id }.toSet()
    val activeDays = remember(habit.activeDaysJson) { DailyOsHelpers.parseActiveDays(habit.activeDaysJson) }
    var menuOpen by remember { mutableStateOf(false) }

    val badgeBgRaw = DailyOsHelpers.parseColor(habit.color.ifBlank { "#1A1917" })
    val invertWhiteInLight = !pal.isDark && DailyOsHelpers.isLightColor(habit.color)
    val invertBlackInDark = pal.isDark && DailyOsHelpers.isDarkColor(habit.color)
    val badgeBg = when {
        invertWhiteInLight -> pal.surface2
        invertBlackInDark -> Color(0xFFF0F0F0)
        else -> badgeBgRaw
    }
    val badgeTint = when {
        invertWhiteInLight -> pal.text
        invertBlackInDark -> Color(0xFF0F0F0F)
        DailyOsHelpers.isLightColor(habit.color) -> Color(0xFF1A1917)
        else -> Color.White
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (scheduled) 1f else 0.48f)
            .clip(RoundedCornerShape(12.dp))
            .background(pal.surface)
            .border(1.dp, pal.border, RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleCollapse(habit.id) }
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeBg)
                    .border(if (invertWhiteInLight) 1.dp else 0.dp, pal.border, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = DailyOsHelpers.iconFor(habit.icon),
                    contentDescription = null,
                    tint = badgeTint,
                    modifier = Modifier.size(16.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = habit.name,
                    fontFamily = UiSans,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pal.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val catTxt = habit.category.ifBlank { "General" }
                val schedTxt = if (activeDays.isEmpty()) "Setiap hari" else activeDays.sorted().joinToString(", ") { DailyOsHelpers.dayShortLabel(it) }
                Text(
                    text = "$catTxt · $schedTxt",
                    fontFamily = UiSans,
                    fontSize = 11.5.sp,
                    color = pal.text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!scheduled) {
                    Text(
                        text = "Tidak dijadwalkan hari ini",
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        color = pal.text3
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    imageVector = if (habit.collapsed) Icons.Outlined.ChevronRight else Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "Toggle",
                    tint = pal.text3,
                    modifier = Modifier.size(18.dp)
                )
                Box {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .clickable { menuOpen = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.MoreHoriz, contentDescription = "Menu", tint = pal.text2, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = pal.surface
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edit", color = pal.text, fontSize = 13.sp) },
                            onClick = { menuOpen = false; onEdit() }
                        )
                        DropdownMenuItem(
                            text = { Text("Geser Naik", color = pal.text, fontSize = 13.sp) },
                            onClick = { menuOpen = false; onMoveUp() }
                        )
                        DropdownMenuItem(
                            text = { Text("Geser Turun", color = pal.text, fontSize = 13.sp) },
                            onClick = { menuOpen = false; onMoveDown() }
                        )
                        DropdownMenuItem(
                            text = { Text("Hapus", color = pal.urgent, fontSize = 13.sp) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }
        }

        if (!habit.collapsed) {
            HorizontalDivider(thickness = 1.dp, color = pal.border)
            val rows = if (subTasks.isEmpty()) listOf(DailyOsSubTask("main", "Selesaikan Habit Ini")) else subTasks
            Column {
                rows.forEachIndexed { idx, sub ->
                    val checked = sub.id in todayLogs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (scheduled) Modifier.clickable { onToggleCheck(habit.id, sub.id) }
                                else Modifier
                            )
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(19.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (checked) pal.accent else Color.Transparent)
                                .border(1.5.dp, if (checked) pal.accent else pal.border, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (checked) {
                                Icon(Icons.Outlined.Check, contentDescription = null, tint = pal.accentFg, modifier = Modifier.size(12.dp))
                            }
                        }
                        Text(
                            text = sub.text,
                            fontFamily = UiSans,
                            fontSize = 13.5.sp,
                            color = if (checked) pal.text3 else pal.text,
                            textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                        )
                    }
                    if (idx < rows.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = pal.border)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DailyOsEmptyState(pal: DailyOsThemePalette, title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 52.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, fontFamily = UiSans, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = pal.text2)
        Text(subtitle, fontFamily = UiSans, fontSize = 12.5.sp, color = pal.text3)
    }
}
