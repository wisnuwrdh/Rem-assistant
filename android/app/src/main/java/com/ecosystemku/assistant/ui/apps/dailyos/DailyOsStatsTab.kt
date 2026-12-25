package com.ecosystemku.assistant.ui.apps.dailyos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.DailyOsHabitEntity
import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import com.ecosystemku.assistant.ui.theme.UiSans
import java.time.YearMonth
import kotlin.math.roundToInt

@Composable
internal fun StatsTabContent(
    pal: DailyOsThemePalette,
    allHabits: List<DailyOsHabitEntity>,
    activeHabits: List<DailyOsHabitEntity>,
    todos: List<DailyOsTodoEntity>,
    today: String,
    chartRangeDays: Int,
    onSelectRange: (Int) -> Unit,
    calMonth: YearMonth,
    onChangeMonth: (Int) -> Unit,
    selectedCalDate: String,
    onSelectCalDate: (String) -> Unit,
    onRequestClearDay: (String) -> Unit
) {
    val streak = remember(allHabits, today) { DailyOsHelpers.calculateOverallStreak(allHabits, today) }
    val todayProg = remember(allHabits, today) { DailyOsHelpers.calculateTodayProgress(allHabits, today) }
    val avg7 = remember(allHabits, today) { DailyOsHelpers.calculate7DayAvgPct(allHabits, today) }
    val trendPoints = remember(allHabits, chartRangeDays, today) {
        DailyOsHelpers.calculateTrendPoints(allHabits, chartRangeDays, today)
    }

    val doneTodos = todos.count { it.done }
    val totalTodos = todos.size
    val todoPct = if (totalTodos == 0) 0 else ((doneTodos.toDouble() / totalTodos) * 100.0).roundToInt()
    val overdueCount = todos.count { !it.done && DailyOsHelpers.isOverdue(it.deadline, today) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section Habit Stats
        item { StatsSectionLabel("HABIT", pal) }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatBoxCard("${activeHabits.size}", "Total Habit", pal, Modifier.weight(1f))
                    StatBoxCard("$streak", "Streak Hari", pal, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatBoxCard("${todayProg[2]}%", "Hari Ini", pal, Modifier.weight(1f))
                    StatBoxCard("$avg7%", "Rata-rata 7H", pal, Modifier.weight(1f))
                }
            }
        }

        // Konsistensi Trend Chart
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(pal.surface)
                    .border(1.dp, pal.border, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Konsistensi", fontFamily = UiSans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(7 to "7 Hari", 30 to "30 Hari", 90 to "3 Bulan").forEach { (days, lbl) ->
                            val sel = chartRangeDays == days
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (sel) pal.accent else pal.surface2)
                                    .clickable { onSelectRange(days) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(lbl, fontFamily = UiSans, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = if (sel) pal.accentFg else pal.text2)
                            }
                        }
                    }
                }

                ConsistencyTrendCanvas(points = trendPoints, pal = pal)
            }
        }

        // Kalender Bulanan
        item {
            CalendarCard(
                pal = pal,
                allHabits = allHabits,
                calMonth = calMonth,
                today = today,
                selectedDate = selectedCalDate,
                onChangeMonth = onChangeMonth,
                onSelectDate = onSelectCalDate,
                onRequestClearDay = onRequestClearDay
            )
        }

        // Section To-Do Stats
        item { StatsSectionLabel("TO-DO", pal, modifier = Modifier.padding(top = 4.dp)) }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatBoxCard("$totalTodos", "Total Task", pal, Modifier.weight(1f))
                    StatBoxCard("$doneTodos", "Selesai", pal, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatBoxCard("$todoPct%", "Completion", pal, Modifier.weight(1f))
                    StatBoxCard("$overdueCount", "Overdue", pal, Modifier.weight(1f), isDanger = overdueCount > 0)
                }
            }
        }

        // Prioritas Breakdown
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(pal.surface)
                    .border(1.dp, pal.border, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Prioritas", fontFamily = UiSans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
                val rows = listOf(
                    Triple("urgent", "Hari Ini (Urgent)", pal.urgent),
                    Triple("soon", "Minggu Ini (Soon)", pal.soon),
                    Triple("normal", "Nanti (Normal)", pal.normal)
                )
                rows.forEach { (key, label, barColor) ->
                    val tot = todos.count { it.priority == key }
                    val dn = todos.count { it.priority == key && it.done }
                    val ratio = if (tot == 0) 0f else (dn.toFloat() / tot.toFloat()).coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label, fontFamily = UiSans, fontSize = 12.sp, color = pal.text2)
                            Text("$dn/$tot", fontFamily = UiSans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(pal.surface2)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(barColor)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsistencyTrendCanvas(
    points: List<Pair<String, Int>>,
    pal: DailyOsThemePalette
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp)
                .padding(top = 6.dp)
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val leftPad = 6.dp.toPx()
                        val rightPad = 6.dp.toPx()
                        val topPad = 8.dp.toPx()
                        val bottomPad = 8.dp.toPx()
                        val w = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                        val h = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                        val gridStrokeWidth = 1.dp.toPx()
                        val gridEndX = leftPad + w
                        val gridYs = listOf(0f, 0.5f, 1f).map { frac -> topPad + h * (1f - frac) }

                        val hasTrend = points.size >= 2
                        val dotCoords: List<Offset>
                        val linePath: Path?
                        val fillPath: Path?
                        val fillBrush: Brush?
                        val lineStroke: Stroke?
                        val dotRadius: Float
                        if (hasTrend) {
                            val stepX = w / (points.size - 1).coerceAtLeast(1)
                            val coords = points.mapIndexed { idx, (_, pct) ->
                                val x = leftPad + stepX * idx
                                val y = topPad + h * (1f - (pct.coerceIn(0, 100) / 100f))
                                Offset(x, y)
                            }
                            linePath = Path().apply {
                                moveTo(coords.first().x, coords.first().y)
                                for (i in 1 until coords.size) {
                                    val p0 = coords[i - 1]
                                    val p1 = coords[i]
                                    val cx = (p0.x + p1.x) / 2f
                                    cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                }
                            }
                            fillPath = Path().apply {
                                addPath(linePath)
                                lineTo(coords.last().x, topPad + h)
                                lineTo(coords.first().x, topPad + h)
                                close()
                            }
                            fillBrush = Brush.verticalGradient(
                                colors = listOf(pal.accent.copy(alpha = 0.14f), pal.accent.copy(alpha = 0.0f)),
                                startY = topPad,
                                endY = topPad + h
                            )
                            lineStroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            dotRadius = 3.dp.toPx()
                            dotCoords = if (points.size <= 14) coords else emptyList()
                        } else {
                            dotCoords = emptyList()
                            linePath = null
                            fillPath = null
                            fillBrush = null
                            lineStroke = null
                            dotRadius = 0f
                        }

                        onDrawBehind {
                            // Horizontal grid lines (0%, 50%, 100%)
                            gridYs.forEach { y ->
                                drawLine(
                                    color = pal.border,
                                    start = Offset(leftPad, y),
                                    end = Offset(gridEndX, y),
                                    strokeWidth = gridStrokeWidth
                                )
                            }

                            if (linePath != null && fillPath != null && fillBrush != null && lineStroke != null) {
                                drawPath(path = fillPath, brush = fillBrush)
                                drawPath(path = linePath, color = pal.accent, style = lineStroke)
                                dotCoords.forEach { c ->
                                    drawCircle(color = pal.accent, radius = dotRadius, center = c)
                                }
                            }
                        }
                    }
            )
        }
        if (points.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(points.first().first, fontFamily = UiSans, fontSize = 10.sp, color = pal.text3)
                Text(points[points.size / 2].first, fontFamily = UiSans, fontSize = 10.sp, color = pal.text3)
                Text("${points.last().first} (${points.last().second}%)", fontFamily = UiSans, fontSize = 10.sp, color = pal.text2)
            }
        }
    }
}

@Composable
internal fun MonthlyCalendarShell(
    pal: DailyOsThemePalette,
    title: String,
    calMonth: YearMonth,
    today: String,
    selectedDate: String,
    onChangeMonth: (Int) -> Unit,
    onSelectDate: (String) -> Unit,
    dayDotsProvider: (dateStr: String, isSelected: Boolean) -> List<Color>,
    detailContent: @Composable ColumnScope.() -> Unit
) {
    val monthTitle = remember(calMonth) {
        DailyOsHelpers.formatMonthYear(calMonth)
    }

    val firstDay = calMonth.atDay(1)
    // Mon = 0 .. Sun = 6
    val leadingBlanks = firstDay.dayOfWeek.value - 1
    val daysInMonth = calMonth.lengthOfMonth()
    val totalCells = leadingBlanks + daysInMonth
    val rows = (totalCells + 6) / 7

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(pal.surface)
            .border(1.dp, pal.border, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontFamily = UiSans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(pal.surface2)
                        .border(1.dp, pal.border, RoundedCornerShape(7.dp))
                        .clickable { onChangeMonth(-1) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = "Bulan Lalu", tint = pal.text, modifier = Modifier.size(16.dp))
                }
                Text(monthTitle, fontFamily = UiSans, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = pal.text)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(pal.surface2)
                        .border(1.dp, pal.border, RoundedCornerShape(7.dp))
                        .clickable { onChangeMonth(1) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "Bulan Depan", tint = pal.text, modifier = Modifier.size(16.dp))
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("S", "S", "R", "K", "J", "S", "M").forEach { d ->
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(d, fontFamily = UiSans, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = pal.text3)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (r in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (c in 0 until 7) {
                        val cellIdx = r * 7 + c
                        val dayNum = cellIdx - leadingBlanks + 1
                        if (dayNum < 1 || dayNum > daysInMonth) {
                            Spacer(modifier = Modifier.weight(1f).height(38.dp))
                        } else {
                            val ds = calMonth.atDay(dayNum).toString()
                            val isToday = ds == today
                            val isSel = ds == selectedDate
                            val dotColors = dayDotsProvider(ds, isSel)

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) pal.accent else Color.Transparent)
                                    .border(
                                        width = if (isToday && !isSel) 1.dp else 0.dp,
                                        color = if (isToday && !isSel) pal.accent else Color.Transparent,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectDate(ds) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "$dayNum",
                                    fontFamily = UiSans,
                                    fontSize = 12.sp,
                                    fontWeight = if (isToday || isSel) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSel) pal.accentFg else pal.text
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.height(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    dotColors.forEach { dotColor ->
                                        Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(dotColor))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = pal.border)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = detailContent)
    }
}

@Composable
private fun CalendarCard(
    pal: DailyOsThemePalette,
    allHabits: List<DailyOsHabitEntity>,
    calMonth: YearMonth,
    today: String,
    selectedDate: String,
    onChangeMonth: (Int) -> Unit,
    onSelectDate: (String) -> Unit,
    onRequestClearDay: (String) -> Unit
) {
    val parsedHistories = remember(allHabits) {
        allHabits.map { h -> h to DailyOsHelpers.parseHistory(h.historyJson) }
    }
    val dayActivities = remember(parsedHistories, selectedDate) {
        parsedHistories.mapNotNull { (h, hist) ->
            val logs = hist[selectedDate].orEmpty()
            if (logs.isEmpty()) null else Triple(h, logs, DailyOsHelpers.parseSubTasks(h.subTasksJson))
        }
    }

    MonthlyCalendarShell(
        pal = pal,
        title = "Kalender Bulanan",
        calMonth = calMonth,
        today = today,
        selectedDate = selectedDate,
        onChangeMonth = onChangeMonth,
        onSelectDate = onSelectDate,
        dayDotsProvider = { ds, isSel ->
            parsedHistories.mapNotNull { (h, hist) ->
                if (hist[ds].orEmpty().isNotEmpty()) {
                    if (isSel) pal.accentFg else DailyOsHelpers.parseColor(h.color.ifBlank { "#1A1917" })
                } else null
            }.take(3)
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = DailyOsHelpers.formatFullDate(selectedDate),
                fontFamily = UiSans,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = pal.text
            )
            if (dayActivities.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(pal.urgentBg)
                        .border(1.dp, pal.urgent.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                        .clickable { onRequestClearDay(selectedDate) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Hapus Data Hari Ini", fontFamily = UiSans, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = pal.urgent)
                }
            }
        }

        if (dayActivities.isEmpty()) {
            Text("Tidak ada aktivitas.", fontFamily = UiSans, fontSize = 12.sp, color = pal.text3)
        } else {
            dayActivities.forEach { (habit, logs, curSubs) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    val dotCol = if (!pal.isDark && DailyOsHelpers.isLightColor(habit.color)) pal.text else DailyOsHelpers.parseColor(habit.color)
                    Box(modifier = Modifier.padding(top = 5.dp).size(8.dp).clip(CircleShape).background(dotCol))
                    Column(modifier = Modifier.weight(1f)) {
                        val title = if (habit.archived) "${habit.name} (dihapus)" else habit.name
                        Text(title, fontFamily = UiSans, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = pal.text)
                        if (logs.any { it.id != "main" }) {
                            logs.forEach { l ->
                                val label = l.text.ifBlank { curSubs.firstOrNull { it.id == l.id }?.text ?: habit.name }
                                Text("· $label", fontFamily = UiSans, fontSize = 11.sp, color = pal.text2)
                            }
                        } else {
                            Text("Selesai", fontFamily = UiSans, fontSize = 11.sp, color = pal.text2)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsSectionLabel(title: String, pal: DailyOsThemePalette, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, fontFamily = UiSans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = pal.text3, letterSpacing = 1.sp)
        HorizontalDivider(modifier = Modifier.weight(1f), thickness = 1.dp, color = pal.border)
    }
}

@Composable
internal fun StatBoxCard(
    value: String,
    label: String,
    pal: DailyOsThemePalette,
    modifier: Modifier = Modifier,
    isDanger: Boolean = false
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(pal.surface)
            .border(1.dp, pal.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = value,
            fontFamily = UiSans,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = if (isDanger) pal.urgent else pal.text
        )
        Text(label, fontFamily = UiSans, fontSize = 11.5.sp, color = pal.text2)
    }
}
