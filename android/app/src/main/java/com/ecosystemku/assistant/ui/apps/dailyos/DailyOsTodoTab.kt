package com.ecosystemku.assistant.ui.apps.dailyos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowRight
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
import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import com.ecosystemku.assistant.ui.theme.UiSans
import java.time.YearMonth

@Composable
internal fun TodoTabContent(
    pal: DailyOsThemePalette,
    todos: List<DailyOsTodoEntity>,
    doneSectionOpen: Boolean,
    today: String,
    viewMode: DailyOsTodoViewMode,
    onChangeViewMode: (DailyOsTodoViewMode) -> Unit,
    calMonth: YearMonth,
    onChangeMonth: (Int) -> Unit,
    selectedDate: String,
    onSelectDate: (String) -> Unit,
    onAddTodoForDate: (String) -> Unit,
    onQuickScheduleTodo: (DailyOsTodoEntity, String) -> Unit,
    onToggleTodo: (String) -> Unit,
    onToggleSubtask: (String, String) -> Unit,
    onToggleDoneOpen: () -> Unit,
    onEditTodo: (DailyOsTodoEntity) -> Unit,
    onMoveTodo: (String, Int) -> Unit,
    onDeleteTodo: (DailyOsTodoEntity) -> Unit
) {
    val openMap = remember { mutableMapOf<String, Boolean>() }
    var unscheduledOpen by remember { mutableStateOf(false) }
    val pending = remember(todos) { todos.filter { !it.done } }
    val completed = remember(todos) { todos.filter { it.done } }
    val unscheduled = remember(todos) { DailyOsHelpers.unscheduledActiveTodos(todos) }
    val groups = remember(pending) {
        listOf(
            "urgent" to "Hari Ini",
            "soon" to "Minggu Ini",
            "normal" to "Nanti"
        ).mapNotNull { (p, label) ->
            val items = pending.filter { it.priority == p }
            if (items.isNotEmpty()) Triple(p, label, items) else null
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "todo_mode_switch") {
            TodoViewModeSwitch(
                pal = pal,
                viewMode = viewMode,
                onChangeViewMode = onChangeViewMode
            )
        }

        if (viewMode == DailyOsTodoViewMode.CALENDAR) {
            item(key = "todo_calendar_card") {
                TodoCalendarCard(
                    pal = pal,
                    todos = todos,
                    calMonth = calMonth,
                    today = today,
                    selectedDate = selectedDate,
                    onChangeMonth = onChangeMonth,
                    onSelectDate = onSelectDate,
                    onAddTodoForDate = onAddTodoForDate,
                    openMap = openMap,
                    onToggleTodo = onToggleTodo,
                    onToggleSubtask = onToggleSubtask,
                    onEditTodo = onEditTodo,
                    onMoveTodo = onMoveTodo,
                    onDeleteTodo = onDeleteTodo
                )
            }

            if (unscheduled.isNotEmpty()) {
                item(key = "todo_unscheduled_card") {
                    UnscheduledTodosCard(
                        pal = pal,
                        unscheduled = unscheduled,
                        selectedDate = selectedDate,
                        expanded = unscheduledOpen,
                        onToggleExpand = { unscheduledOpen = !unscheduledOpen },
                        onQuickSchedule = { todo -> onQuickScheduleTodo(todo, selectedDate) }
                    )
                }
            }
        } else if (todos.isEmpty()) {
            item {
                DailyOsEmptyState(
                    pal = pal,
                    title = "Belum ada task.",
                    subtitle = "Tap + atau gunakan AI Smart To-Do."
                )
            }
        } else {
            groups.forEach { (_, groupLabel, groupItems) ->
                item(key = "hdr_$groupLabel") {
                    Text(
                        text = groupLabel.uppercase(),
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = pal.text3,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp, start = 2.dp)
                    )
                }
                items(groupItems, key = { it.id }) { todo ->
                    TodoCard(
                        pal = pal,
                        todo = todo,
                        today = today,
                        subOpenState = openMap[todo.id] ?: false,
                        onToggleSubOpen = { openMap[todo.id] = !(openMap[todo.id] ?: false) },
                        onToggleTodo = { onToggleTodo(todo.id) },
                        onToggleSubtask = { sid -> onToggleSubtask(todo.id, sid) },
                        onEdit = { onEditTodo(todo) },
                        onMoveUp = { onMoveTodo(todo.id, -1) },
                        onMoveDown = { onMoveTodo(todo.id, 1) },
                        onDelete = { onDeleteTodo(todo) }
                    )
                }
            }

            if (completed.isNotEmpty()) {
                item(key = "done_toggle") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleDoneOpen)
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (doneSectionOpen) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = pal.text3,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "SELESAI (${completed.size})",
                            fontFamily = UiSans,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = pal.text3,
                            letterSpacing = 0.7.sp
                        )
                    }
                }
                if (doneSectionOpen) {
                    items(completed, key = { "done_${it.id}" }) { todo ->
                        TodoCard(
                            pal = pal,
                            todo = todo,
                            today = today,
                            subOpenState = openMap[todo.id] ?: false,
                            onToggleSubOpen = { openMap[todo.id] = !(openMap[todo.id] ?: false) },
                            onToggleTodo = { onToggleTodo(todo.id) },
                            onToggleSubtask = { sid -> onToggleSubtask(todo.id, sid) },
                            onEdit = { onEditTodo(todo) },
                            onMoveUp = { onMoveTodo(todo.id, -1) },
                            onMoveDown = { onMoveTodo(todo.id, 1) },
                            onDelete = { onDeleteTodo(todo) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TodoViewModeSwitch(
    pal: DailyOsThemePalette,
    viewMode: DailyOsTodoViewMode,
    onChangeViewMode: (DailyOsTodoViewMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(pal.surface2)
            .border(1.dp, pal.border, RoundedCornerShape(10.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        listOf(
            DailyOsTodoViewMode.LIST to "Daftar",
            DailyOsTodoViewMode.CALENDAR to "Kalender"
        ).forEach { (mode, label) ->
            val active = viewMode == mode
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (active) pal.accent else Color.Transparent)
                    .clickable { onChangeViewMode(mode) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontFamily = UiSans,
                    fontSize = 12.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) pal.accentFg else pal.text2
                )
            }
        }
    }
}

@Composable
private fun TodoCalendarCard(
    pal: DailyOsThemePalette,
    todos: List<DailyOsTodoEntity>,
    calMonth: YearMonth,
    today: String,
    selectedDate: String,
    onChangeMonth: (Int) -> Unit,
    onSelectDate: (String) -> Unit,
    onAddTodoForDate: (String) -> Unit,
    openMap: MutableMap<String, Boolean>,
    onToggleTodo: (String) -> Unit,
    onToggleSubtask: (String, String) -> Unit,
    onEditTodo: (DailyOsTodoEntity) -> Unit,
    onMoveTodo: (String, Int) -> Unit,
    onDeleteTodo: (DailyOsTodoEntity) -> Unit
) {
    val dayTodos = remember(todos, selectedDate) { DailyOsHelpers.todosForDate(todos, selectedDate) }

    MonthlyCalendarShell(
        pal = pal,
        title = "Kalender Jadwal",
        calMonth = calMonth,
        today = today,
        selectedDate = selectedDate,
        onChangeMonth = onChangeMonth,
        onSelectDate = onSelectDate,
        dayDotsProvider = { ds, isSel ->
            DailyOsHelpers.todoCalendarDots(todos, ds).map { dot ->
                when {
                    isSel -> pal.accentFg
                    dot.done -> pal.text3
                    dot.priority == "urgent" -> pal.urgent
                    dot.priority == "soon" -> pal.soon
                    else -> pal.normal
                }
            }
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = DailyOsHelpers.formatFullDate(selectedDate),
                    fontFamily = UiSans,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pal.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (selectedDate == today) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(pal.surface2)
                            .border(1.dp, pal.border, RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("Hari Ini", fontFamily = UiSans, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = pal.text2)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(pal.accent)
                    .clickable { onAddTodoForDate(selectedDate) }
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text("+ Jadwalkan", fontFamily = UiSans, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = pal.accentFg)
            }
        }

        if (dayTodos.isEmpty()) {
            Text("Belum ada jadwal untuk tanggal ini.", fontFamily = UiSans, fontSize = 12.sp, color = pal.text3)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                dayTodos.forEach { todo ->
                    TodoCard(
                        pal = pal,
                        todo = todo,
                        today = today,
                        subOpenState = openMap[todo.id] ?: false,
                        onToggleSubOpen = { openMap[todo.id] = !(openMap[todo.id] ?: false) },
                        onToggleTodo = { onToggleTodo(todo.id) },
                        onToggleSubtask = { sid -> onToggleSubtask(todo.id, sid) },
                        onEdit = { onEditTodo(todo) },
                        onMoveUp = { onMoveTodo(todo.id, -1) },
                        onMoveDown = { onMoveTodo(todo.id, 1) },
                        onDelete = { onDeleteTodo(todo) }
                    )
                }
            }
        }
    }
}

@Composable
private fun UnscheduledTodosCard(
    pal: DailyOsThemePalette,
    unscheduled: List<DailyOsTodoEntity>,
    selectedDate: String,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onQuickSchedule: (DailyOsTodoEntity) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(pal.surface)
            .border(1.dp, pal.border, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = pal.text3,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "BELUM DIJADWALKAN (${unscheduled.size})",
                    fontFamily = UiSans,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pal.text2,
                    letterSpacing = 0.6.sp
                )
            }
            Text(
                text = "Tap ke ${DailyOsHelpers.formatShortDate(selectedDate)}",
                fontFamily = UiSans,
                fontSize = 11.sp,
                color = pal.text3
            )
        }

        if (expanded) {
            HorizontalDivider(thickness = 1.dp, color = pal.border)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                unscheduled.forEach { todo ->
                    val dotColor = when (todo.priority) {
                        "urgent" -> pal.urgent
                        "soon" -> pal.soon
                        else -> pal.normal
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(pal.surface2)
                            .border(1.dp, pal.border, RoundedCornerShape(9.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                        Text(
                            text = todo.title,
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            color = pal.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(pal.surface)
                                .border(1.dp, pal.border, RoundedCornerShape(6.dp))
                                .clickable { onQuickSchedule(todo) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Taruh Tgl Ini", fontFamily = UiSans, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodoCard(
    pal: DailyOsThemePalette,
    todo: DailyOsTodoEntity,
    today: String,
    subOpenState: Boolean,
    onToggleSubOpen: () -> Unit,
    onToggleTodo: () -> Unit,
    onToggleSubtask: (String) -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val subs = remember(todo.subtasksJson) { DailyOsHelpers.parseTodoSubtasks(todo.subtasksJson) }
    val doneSubs = subs.count { it.done }
    val overdue = !todo.done && DailyOsHelpers.isOverdue(todo.deadline, today)
    var subOpen by remember(todo.id) { mutableStateOf(subOpenState) }
    var menuOpen by remember { mutableStateOf(false) }

    val (priLabel, priFg, priBg) = when (todo.priority) {
        "urgent" -> Triple("Hari Ini", pal.urgent, pal.urgentBg)
        "soon" -> Triple("Minggu Ini", pal.soon, pal.soonBg)
        else -> Triple("Nanti", pal.normal, pal.normalBg)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (todo.done) 0.58f else 1f)
            .clip(RoundedCornerShape(11.dp))
            .background(pal.surface)
            .border(1.dp, pal.border, RoundedCornerShape(11.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (todo.done) pal.accent else Color.Transparent)
                    .border(1.5.dp, if (todo.done) pal.accent else pal.border, RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleTodo),
                contentAlignment = Alignment.Center
            ) {
                if (todo.done) {
                    Icon(Icons.Outlined.Check, contentDescription = null, tint = pal.accentFg, modifier = Modifier.size(13.dp))
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = todo.title,
                    fontFamily = UiSans,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (todo.done) pal.text3 else pal.text,
                    textDecoration = if (todo.done) TextDecoration.LineThrough else TextDecoration.None
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(priBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(priLabel, fontFamily = UiSans, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = priFg)
                    }
                    if (todo.deadline.isNotBlank()) {
                        Text(
                            text = (if (overdue) "! " else "") + DailyOsHelpers.formatShortDate(todo.deadline),
                            fontFamily = UiSans,
                            fontSize = 11.sp,
                            fontWeight = if (overdue) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (overdue) pal.urgent else pal.text2
                        )
                    }
                    if (subs.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .clickable {
                                    subOpen = !subOpen
                                    onToggleSubOpen()
                                }
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "$doneSubs/${subs.size} subtask",
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                color = pal.text2
                            )
                            Icon(
                                imageVector = if (subOpen) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = pal.text3,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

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

        if (subs.isNotEmpty() && subOpen) {
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(thickness = 1.dp, color = pal.border)
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier.padding(start = 28.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                subs.forEach { s ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleSubtask(s.id) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(15.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (s.done) pal.accent else Color.Transparent)
                                .border(1.5.dp, if (s.done) pal.accent else pal.border, RoundedCornerShape(4.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (s.done) {
                                Icon(Icons.Outlined.Check, contentDescription = null, tint = pal.accentFg, modifier = Modifier.size(10.dp))
                            }
                        }
                        Text(
                            text = s.text,
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            color = if (s.done) pal.text3 else pal.text2,
                            textDecoration = if (s.done) TextDecoration.LineThrough else TextDecoration.None
                        )
                    }
                }
            }
        }
    }
}
