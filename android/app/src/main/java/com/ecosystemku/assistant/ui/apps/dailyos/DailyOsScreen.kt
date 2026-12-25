package com.ecosystemku.assistant.ui.apps.dailyos

import android.content.Intent
import com.ecosystemku.assistant.ui.components.LocalRemToast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.ecosystemku.assistant.data.local.DailyOsHabitEntity
import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import com.ecosystemku.assistant.data.network.DailyOsAiResult
import com.ecosystemku.assistant.data.network.DailyOsParsedTodoDto
import com.ecosystemku.assistant.data.network.DailyOsRekomTodoDto
import com.ecosystemku.assistant.ui.apps.SafFileIo
import com.ecosystemku.assistant.ui.theme.UiSans
import kotlinx.coroutines.launch
import java.io.File
import java.time.YearMonth

private sealed interface ConfirmRequest {
    data class DeleteHabit(val habit: DailyOsHabitEntity) : ConfirmRequest
    data class DeleteTodo(val todo: DailyOsTodoEntity) : ConfirmRequest
    data class ClearDayHistory(val dateStr: String) : ConfirmRequest
    data class RestoreJson(val raw: String) : ConfirmRequest
    data object ResetAll : ConfirmRequest
}

@Composable
fun DailyOsScreen(
    uiState: DailyOsUiState,
    actions: DailyOsActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val remToast = LocalRemToast.current
    val pal = remember(uiState.isDarkTheme) { DailyOsHelpers.palette(uiState.isDarkTheme) }

    var activeTab by remember { mutableStateOf(DailyOsTab.HABIT) }
    var previousMainTab by remember { mutableStateOf(DailyOsTab.HABIT) }
    var editingHabit by remember { mutableStateOf<DailyOsHabitEntity?>(null) }
    var showHabitModal by remember { mutableStateOf(false) }
    var editingTodo by remember { mutableStateOf<DailyOsTodoEntity?>(null) }
    var showTodoModal by remember { mutableStateOf(false) }
    var todoInitialDeadline by remember { mutableStateOf("") }
    var confirmReq by remember { mutableStateOf<ConfirmRequest?>(null) }

    // To-Do calendar state
    var todoViewMode by remember { mutableStateOf(DailyOsTodoViewMode.LIST) }
    var todoCalMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedTodoDate by remember { mutableStateOf(DailyOsHelpers.todayStr()) }

    // Stats state
    var chartRangeDays by remember { mutableIntStateOf(7) }
    var calMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedCalDate by remember { mutableStateOf(DailyOsHelpers.todayStr()) }

    // AI tab state
    var coachLoading by remember { mutableStateOf(false) }
    var coachText by remember { mutableStateOf<String?>(null) }
    var coachError by remember { mutableStateOf<String?>(null) }
    var smartInput by remember { mutableStateOf("") }
    var parseLoading by remember { mutableStateOf(false) }
    var parsedPreview by remember { mutableStateOf<List<DailyOsParsedTodoDto>?>(null) }
    var parseError by remember { mutableStateOf<String?>(null) }
    var rekomLoading by remember { mutableStateOf(false) }
    var rekomPreview by remember { mutableStateOf<List<DailyOsRekomTodoDto>?>(null) }
    var rekomError by remember { mutableStateOf<String?>(null) }

    // Settings state
    var notifHabitInput by remember(uiState.notifHabitTime) { mutableStateOf(uiState.notifHabitTime) }
    var notifTodoInput by remember(uiState.notifTodoTime) { mutableStateOf(uiState.notifTodoTime) }

    BackHandler {
        if (activeTab == DailyOsTab.SETTINGS) {
            activeTab = previousMainTab
        } else {
            onClose()
        }
    }

    fun fetchCoach() {
        if (coachLoading) return
        coachLoading = true
        coachError = null
        scope.launch {
            when (val res = actions.onGetAiCoach()) {
                is DailyOsAiResult.Success -> coachText = res.data
                is DailyOsAiResult.Failure -> coachError = res.message
            }
            coachLoading = false
        }
    }

    LaunchedEffect(activeTab) {
        if (activeTab == DailyOsTab.AI && coachText == null && !coachLoading) {
            fetchCoach()
        }
    }

    fun shareExportFile(fileName: String, content: String, mimeType: String, title: String) {
        scope.launch {
            SafFileIo.runIo {
                val file = File(context.cacheDir, fileName)
                file.writeText(content, Charsets.UTF_8)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.onSuccess { uri ->
                runCatching {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = mimeType
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, title))
                }.onFailure {
                    remToast?.warning("Gagal mengekspor file")
                }
            }.onFailure {
                remToast?.warning("Gagal mengekspor file")
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = SafFileIo.readUtf8(context, uri).getOrNull()
                if (raw.isNullOrBlank()) {
                    remToast?.warning("Gagal membaca file JSON")
                } else {
                    confirmReq = ConfirmRequest.RestoreJson(raw)
                }
            }
        }
    }

    val today = DailyOsHelpers.todayStr()
    val activeHabits = remember(uiState.habits) { uiState.habits.filter { !it.archived } }
    val totalXp = remember(uiState.habits) { DailyOsHelpers.recalculateXp(uiState.habits) }
    val level = (totalXp / 100) + 1
    val xpFill = (totalXp % 100) / 100f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pal.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar
            DailyOsTopBar(
                pal = pal,
                isSettingsTab = activeTab == DailyOsTab.SETTINGS,
                isDarkTheme = uiState.isDarkTheme,
                onBack = {
                    if (activeTab == DailyOsTab.SETTINGS) activeTab = previousMainTab else onClose()
                },
                onToggleSettings = {
                    if (activeTab == DailyOsTab.SETTINGS) {
                        activeTab = previousMainTab
                    } else {
                        previousMainTab = activeTab
                        activeTab = DailyOsTab.SETTINGS
                    }
                },
                onToggleTheme = { actions.onToggleTheme() }
            )

            // Main Content Area
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                DailyOsTabHost(
                    activeTab = activeTab, pal = pal, uiState = uiState, actions = actions,
                    activeHabits = activeHabits, totalXp = totalXp, level = level, xpFill = xpFill, today = today,
                    todoViewMode = todoViewMode, onChangeTodoViewMode = { todoViewMode = it },
                    todoCalMonth = todoCalMonth, onChangeTodoMonth = { delta -> todoCalMonth = todoCalMonth.plusMonths(delta.toLong()) },
                    selectedTodoDate = selectedTodoDate, onSelectTodoDate = { selectedTodoDate = it },
                    chartRangeDays = chartRangeDays, onSelectChartRange = { chartRangeDays = it },
                    calMonth = calMonth, onChangeStatsMonth = { delta -> calMonth = calMonth.plusMonths(delta.toLong()) },
                    selectedCalDate = selectedCalDate, onSelectStatsDate = { selectedCalDate = it },
                    coachLoading = coachLoading, coachText = coachText, coachError = coachError,
                    onRefreshCoach = { fetchCoach() },
                    smartInput = smartInput, onSmartInputChange = { smartInput = it },
                    parseLoading = parseLoading, parsedPreview = parsedPreview, parseError = parseError,
                    onParseSmart = {
                        val clean = smartInput.trim()
                        if (clean.isEmpty()) {
                            remToast?.warning("Ketik task terlebih dahulu")
                        } else {
                            parseLoading = true; parseError = null; parsedPreview = null
                            scope.launch {
                                when (val res = actions.onParseSmartTodo(clean)) {
                                    is DailyOsAiResult.Success -> parsedPreview = res.data
                                    is DailyOsAiResult.Failure -> parseError = res.message
                                }
                                parseLoading = false
                            }
                        }
                    },
                    onClearParsedInput = { parsedPreview = null; smartInput = "" },
                    rekomLoading = rekomLoading, rekomPreview = rekomPreview, rekomError = rekomError,
                    onRequestRekom = {
                        rekomLoading = true; rekomError = null; rekomPreview = null
                        scope.launch {
                            when (val res = actions.onGetAiRecommendations()) {
                                is DailyOsAiResult.Success -> rekomPreview = res.data
                                is DailyOsAiResult.Failure -> rekomError = res.message
                            }
                            rekomLoading = false
                        }
                    },
                    onDismissRekomItem = { idx ->
                        rekomPreview = rekomPreview?.filterIndexed { i, _ -> i != idx }?.takeIf { it.isNotEmpty() }
                    },
                    onClearRekom = { rekomPreview = null },
                    notifHabitInput = notifHabitInput, notifTodoInput = notifTodoInput,
                    onNotifHabitChange = { notifHabitInput = it }, onNotifTodoChange = { notifTodoInput = it },
                    onEditHabit = { h -> editingHabit = h; showHabitModal = true },
                    onAddTodoForDate = { ds -> editingTodo = null; todoInitialDeadline = ds; showTodoModal = true },
                    onEditTodo = { t -> editingTodo = t; todoInitialDeadline = ""; showTodoModal = true },
                    onRestoreJson = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                    onShareExport = ::shareExportFile, onRequestConfirm = { confirmReq = it },
                    onToastSuccess = { remToast?.success(it) }, onToastWarning = { remToast?.warning(it) }
                )

                // FAB for Habit & To-Do tabs
                if (activeTab == DailyOsTab.HABIT || activeTab == DailyOsTab.TODO) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                            .size(50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(pal.accent)
                            .clickable {
                                if (activeTab == DailyOsTab.HABIT) {
                                    editingHabit = null
                                    showHabitModal = true
                                } else {
                                    editingTodo = null
                                    todoInitialDeadline = if (todoViewMode == DailyOsTodoViewMode.CALENDAR) selectedTodoDate else ""
                                    showTodoModal = true
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Tambah", tint = pal.accentFg, modifier = Modifier.size(22.dp))
                    }
                }
            }

            DailyOsBottomNav(
                pal = pal,
                activeTab = activeTab,
                onSelectTab = { tab ->
                    activeTab = tab
                    previousMainTab = tab
                }
            )
        }
    }

    // Modals
    if (showHabitModal) {
        HabitEditorModal(
            pal = pal,
            editHabit = editingHabit,
            onDismiss = { showHabitModal = false },
            onSave = { editId, name, category, color, icon, activeDays, subTasks ->
                scope.launch {
                    actions.onSaveHabit(editId, name, category, color, icon, activeDays, subTasks)
                    showHabitModal = false
                }
            }
        )
    }

    if (showTodoModal) {
        TodoEditorModal(
            pal = pal,
            editTodo = editingTodo,
            initialDeadline = todoInitialDeadline,
            onDismiss = {
                showTodoModal = false
                todoInitialDeadline = ""
            },
            onSave = { editId, title, priority, deadline, subtaskTexts ->
                scope.launch {
                    actions.onSaveTodo(editId, title, priority, deadline, subtaskTexts)
                    showTodoModal = false
                    todoInitialDeadline = ""
                }
            }
        )
    }

    DailyOsConfirmHost(
        pal = pal,
        confirmReq = confirmReq,
        actions = actions,
        onToastSuccess = { remToast?.success(it) },
        onToastWarning = { remToast?.warning(it) },
        onDismiss = { confirmReq = null },
        onAfterReset = {
            coachText = null
            parsedPreview = null
            rekomPreview = null
        }
    )
}

@Composable
private fun DailyOsTopBar(
    pal: DailyOsThemePalette,
    isSettingsTab: Boolean,
    isDarkTheme: Boolean,
    onBack: () -> Unit,
    onToggleSettings: () -> Unit,
    onToggleTheme: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(pal.bg)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(pal.surface2)
                    .border(1.dp, pal.border, RoundedCornerShape(10.dp))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali", tint = pal.text, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(
                    text = "Daily OS",
                    fontFamily = UiSans,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = pal.text,
                    letterSpacing = (-0.4).sp
                )
                Text(
                    text = if (isSettingsTab) "Pengaturan" else DailyOsHelpers.formatTopDate(),
                    fontFamily = UiSans,
                    fontSize = 11.5.sp,
                    color = pal.text2
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isSettingsOpen = isSettingsTab
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSettingsOpen) pal.accent else pal.surface2)
                    .border(1.dp, if (isSettingsOpen) pal.accent else pal.border, RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Pengaturan",
                    tint = if (isSettingsOpen) pal.accentFg else pal.text2,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(pal.surface2)
                    .border(1.dp, pal.border, RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleTheme),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                    contentDescription = "Ganti Tema",
                    tint = pal.text2,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
    HorizontalDivider(thickness = 1.dp, color = pal.border)
}

@Composable
private fun DailyOsBottomNav(
    pal: DailyOsThemePalette,
    activeTab: DailyOsTab,
    onSelectTab: (DailyOsTab) -> Unit
) {
    HorizontalDivider(thickness = 1.dp, color = pal.border)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(pal.surface)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val navItems = listOf(
            Triple(DailyOsTab.HABIT, "Habit", Icons.Outlined.CheckBox),
            Triple(DailyOsTab.TODO, "To-Do", Icons.AutoMirrored.Outlined.FormatListBulleted),
            Triple(DailyOsTab.STATS, "Statistik", Icons.Outlined.BarChart),
            Triple(DailyOsTab.AI, "AI", Icons.Outlined.AutoAwesome)
        )
        navItems.forEach { (tab, label, icon) ->
            val active = activeTab == tab
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectTab(tab) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) pal.text else pal.text3,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = label,
                    fontFamily = UiSans,
                    fontSize = 10.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) pal.text else pal.text3
                )
            }
        }
    }
}

@Composable
private fun DailyOsConfirmHost(
    pal: DailyOsThemePalette,
    confirmReq: ConfirmRequest?,
    actions: DailyOsActions,
    onToastSuccess: (String) -> Unit,
    onToastWarning: (String) -> Unit,
    onDismiss: () -> Unit,
    onAfterReset: () -> Unit
) {
    val scope = rememberCoroutineScope()
    confirmReq?.let { req ->
        when (req) {
            is ConfirmRequest.DeleteHabit -> DailyOsConfirmDialog(
                pal = pal,
                title = "Hapus Habit",
                message = "Yakin ingin menghapus \"${req.habit.name}\"? XP yang sudah didapat dan riwayatnya akan tetap tersimpan.",
                confirmLabel = "Hapus",
                isDanger = true,
                onDismiss = onDismiss,
                onConfirm = {
                    scope.launch {
                        actions.onDeleteHabit(req.habit.id)
                        onDismiss()
                    }
                }
            )
            is ConfirmRequest.DeleteTodo -> DailyOsConfirmDialog(
                pal = pal,
                title = "Hapus To-Do",
                message = "Yakin ingin menghapus task \"${req.todo.title}\"?",
                confirmLabel = "Hapus",
                isDanger = true,
                onDismiss = onDismiss,
                onConfirm = {
                    scope.launch {
                        actions.onDeleteTodo(req.todo.id)
                        onDismiss()
                    }
                }
            )
            is ConfirmRequest.ClearDayHistory -> DailyOsConfirmDialog(
                pal = pal,
                title = "Hapus Data Hari Ini",
                message = "Hapus semua catatan penyelesaian habit pada tanggal ${DailyOsHelpers.formatFullDate(req.dateStr)}? XP akan dihitung ulang secara otomatis.",
                confirmLabel = "Hapus",
                isDanger = true,
                onDismiss = onDismiss,
                onConfirm = {
                    scope.launch {
                        val removed = actions.onClearDayHistory(req.dateStr)
                        onDismiss()
                        onToastSuccess("$removed aktivitas habit dihapus")
                    }
                }
            )
            is ConfirmRequest.RestoreJson -> DailyOsConfirmDialog(
                pal = pal,
                title = "Restore Backup JSON",
                message = "Data habit dan to-do saat ini akan diganti dengan data dari file backup. Lanjutkan?",
                confirmLabel = "Restore",
                isDanger = false,
                onDismiss = onDismiss,
                onConfirm = {
                    scope.launch {
                        val res = actions.onImportJson(req.raw)
                        onDismiss()
                        res.onSuccess { (hCount, tCount) ->
                            onToastSuccess("Restore berhasil ($hCount habit, $tCount task)")
                        }.onFailure {
                            onToastWarning("Format file backup tidak valid")
                        }
                    }
                }
            )
            is ConfirmRequest.ResetAll -> DailyOsConfirmDialog(
                pal = pal,
                title = "Reset Aplikasi",
                message = "Semua data habit, to-do, riwayat, dan XP akan dihapus permanen. Yakin?",
                confirmLabel = "Reset Semua",
                isDanger = true,
                onDismiss = onDismiss,
                onConfirm = {
                    scope.launch {
                        actions.onResetAll()
                        onAfterReset()
                        onDismiss()
                        onToastSuccess("Semua data Daily OS direset")
                    }
                }
            )
        }
    }
}

@Composable
private fun SettingsTabContent(
    pal: DailyOsThemePalette,
    notifHabitTime: String,
    notifTodoTime: String,
    onNotifHabitChange: (String) -> Unit,
    onNotifTodoChange: (String) -> Unit,
    onSaveNotif: () -> Unit,
    onExportSummary: (kind: String, offset: Int) -> Unit,
    onBackupJson: () -> Unit,
    onRestoreJson: () -> Unit,
    onExportCsv: () -> Unit,
    onRequestReset: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Notifikasi Harian
        item {
            SettingsCardBlock("Notifikasi Harian", pal) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Jam Pengingat Habit", fontFamily = UiSans, fontSize = 11.5.sp, color = pal.text2)
                        TimeField(value = notifHabitTime, onValueChange = onNotifHabitChange, pal = pal)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Jam Pengingat To-Do", fontFamily = UiSans, fontSize = 11.5.sp, color = pal.text2)
                        TimeField(value = notifTodoTime, onValueChange = onNotifTodoChange, pal = pal)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(pal.accent)
                        .clickable(onClick = onSaveNotif)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Simpan Pengaturan Notifikasi", fontFamily = UiSans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = pal.accentFg)
                }
            }
        }

        // Summary & Evaluasi (.md)
        item {
            SettingsCardBlock("Summary & Evaluasi", pal) {
                Text(
                    text = "Unduh laporan capaian habit & to-do sebagai file Markdown (.md).",
                    fontFamily = UiSans,
                    fontSize = 12.sp,
                    color = pal.text2
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SUMMARY MINGGUAN", fontFamily = UiSans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = pal.text3, letterSpacing = 0.6.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryActionBtn("Minggu ini", pal, Modifier.weight(1f)) { onExportSummary("week", 0) }
                        SecondaryActionBtn("Minggu lalu", pal, Modifier.weight(1f)) { onExportSummary("week", 1) }
                    }
                    Text("SUMMARY BULANAN", fontFamily = UiSans, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = pal.text3, letterSpacing = 0.6.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryActionBtn("Bulan ini", pal, Modifier.weight(1f)) { onExportSummary("month", 0) }
                        SecondaryActionBtn("Bulan lalu", pal, Modifier.weight(1f)) { onExportSummary("month", 1) }
                    }
                }
            }
        }

        // Data Habit (Backup / Restore / CSV)
        item {
            SettingsCardBlock("Data Habit", pal) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryActionBtn("Backup Data (JSON v3)", pal, Modifier.fillMaxWidth(), onBackupJson)
                    SecondaryActionBtn("Restore Data (JSON)", pal, Modifier.fillMaxWidth(), onRestoreJson)
                    SecondaryActionBtn("Ekspor CSV", pal, Modifier.fillMaxWidth(), onExportCsv)
                }
            }
        }

        // Danger Zone
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(pal.surface)
                    .border(1.dp, pal.urgent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Danger Zone", fontFamily = UiSans, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = pal.urgent)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(pal.urgentBg)
                        .border(1.dp, pal.urgent.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                        .clickable(onClick = onRequestReset)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Reset Aplikasi", fontFamily = UiSans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = pal.urgent)
                }
            }
        }
    }
}

@Composable
private fun SettingsCardBlock(
    title: String,
    pal: DailyOsThemePalette,
    content: @Composable () -> Unit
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
        Text(title, fontFamily = UiSans, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
        content()
    }
}

@Composable
private fun SecondaryActionBtn(
    label: String,
    pal: DailyOsThemePalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(pal.surface2)
            .border(1.dp, pal.border, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontFamily = UiSans, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = pal.text)
    }
}

@Composable
private fun TimeField(value: String, onValueChange: (String) -> Unit, pal: DailyOsThemePalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(pal.surface2)
            .border(1.dp, pal.border, RoundedCornerShape(9.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = { if (it.length <= 5) onValueChange(it) },
            singleLine = true,
            textStyle = TextStyle(fontFamily = UiSans, fontSize = 13.sp, color = pal.text),
            cursorBrush = SolidColor(pal.accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun DailyOsTabHost(
    activeTab: DailyOsTab,
    pal: DailyOsThemePalette,
    uiState: DailyOsUiState,
    actions: DailyOsActions,
    activeHabits: List<DailyOsHabitEntity>,
    totalXp: Int,
    level: Int,
    xpFill: Float,
    today: String,
    todoViewMode: DailyOsTodoViewMode,
    onChangeTodoViewMode: (DailyOsTodoViewMode) -> Unit,
    todoCalMonth: YearMonth,
    onChangeTodoMonth: (Int) -> Unit,
    selectedTodoDate: String,
    onSelectTodoDate: (String) -> Unit,
    chartRangeDays: Int,
    onSelectChartRange: (Int) -> Unit,
    calMonth: YearMonth,
    onChangeStatsMonth: (Int) -> Unit,
    selectedCalDate: String,
    onSelectStatsDate: (String) -> Unit,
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
    onClearParsedInput: () -> Unit,
    rekomLoading: Boolean,
    rekomPreview: List<DailyOsRekomTodoDto>?,
    rekomError: String?,
    onRequestRekom: () -> Unit,
    onDismissRekomItem: (Int) -> Unit,
    onClearRekom: () -> Unit,
    notifHabitInput: String,
    notifTodoInput: String,
    onNotifHabitChange: (String) -> Unit,
    onNotifTodoChange: (String) -> Unit,
    onEditHabit: (DailyOsHabitEntity) -> Unit,
    onAddTodoForDate: (String) -> Unit,
    onEditTodo: (DailyOsTodoEntity) -> Unit,
    onRestoreJson: () -> Unit,
    onShareExport: (String, String, String, String) -> Unit,
    onRequestConfirm: (ConfirmRequest) -> Unit,
    onToastSuccess: (String) -> Unit,
    onToastWarning: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    when (activeTab) {
        DailyOsTab.HABIT -> HabitTabContent(
            pal = pal,
            habits = activeHabits,
            totalXp = totalXp,
            level = level,
            xpFill = xpFill,
            today = today,
            onToggleCheck = { hid, sid -> scope.launch { actions.onToggleHabitCheck(hid, sid) } },
            onToggleCollapse = { hid -> scope.launch { actions.onToggleHabitCollapse(hid) } },
            onEditHabit = onEditHabit,
            onMoveHabit = { hid, delta -> scope.launch { actions.onMoveHabit(hid, delta) } },
            onDeleteHabit = { h -> onRequestConfirm(ConfirmRequest.DeleteHabit(h)) }
        )

        DailyOsTab.TODO -> TodoTabContent(
            pal = pal,
            todos = uiState.todos,
            doneSectionOpen = uiState.doneSectionOpen,
            today = today,
            viewMode = todoViewMode,
            onChangeViewMode = onChangeTodoViewMode,
            calMonth = todoCalMonth,
            onChangeMonth = onChangeTodoMonth,
            selectedDate = selectedTodoDate,
            onSelectDate = onSelectTodoDate,
            onAddTodoForDate = onAddTodoForDate,
            onQuickScheduleTodo = { todo, ds ->
                scope.launch {
                    val subs = DailyOsHelpers.parseTodoSubtasks(todo.subtasksJson).map { it.text }
                    actions.onSaveTodo(todo.id, todo.title, todo.priority, ds, subs)
                    onToastSuccess("Dijadwalkan ke ${DailyOsHelpers.formatShortDate(ds)}")
                }
            },
            onToggleTodo = { tid -> scope.launch { actions.onToggleTodo(tid) } },
            onToggleSubtask = { tid, sid -> scope.launch { actions.onToggleTodoSubtask(tid, sid) } },
            onToggleDoneOpen = actions.onToggleDoneSectionOpen,
            onEditTodo = onEditTodo,
            onMoveTodo = { tid, delta -> scope.launch { actions.onMoveTodo(tid, delta) } },
            onDeleteTodo = { t -> onRequestConfirm(ConfirmRequest.DeleteTodo(t)) }
        )

        DailyOsTab.STATS -> StatsTabContent(
            pal = pal,
            allHabits = uiState.habits,
            activeHabits = activeHabits,
            todos = uiState.todos,
            today = today,
            chartRangeDays = chartRangeDays,
            onSelectRange = onSelectChartRange,
            calMonth = calMonth,
            onChangeMonth = onChangeStatsMonth,
            selectedCalDate = selectedCalDate,
            onSelectCalDate = onSelectStatsDate,
            onRequestClearDay = { ds -> onRequestConfirm(ConfirmRequest.ClearDayHistory(ds)) }
        )

        DailyOsTab.AI -> AiTabContent(
            pal = pal,
            activeHabits = activeHabits,
            today = today,
            coachLoading = coachLoading,
            coachText = coachText,
            coachError = coachError,
            onRefreshCoach = onRefreshCoach,
            smartInput = smartInput,
            onSmartInputChange = onSmartInputChange,
            parseLoading = parseLoading,
            parsedPreview = parsedPreview,
            parseError = parseError,
            onParseSmart = onParseSmart,
            onConfirmParsed = { tasks ->
                scope.launch {
                    actions.onAddParsedTodos(tasks)
                    onClearParsedInput()
                    onToastSuccess("${tasks.size} task ditambahkan ke To-Do")
                }
            },
            rekomLoading = rekomLoading,
            rekomPreview = rekomPreview,
            rekomError = rekomError,
            onRequestRekom = onRequestRekom,
            onDismissRekomItem = onDismissRekomItem,
            onConfirmRekom = { tasks ->
                scope.launch {
                    actions.onAddRecommendedTodos(tasks)
                    onClearRekom()
                    onToastSuccess("${tasks.size} rekomendasi ditambahkan ke To-Do")
                }
            }
        )

        DailyOsTab.SETTINGS -> SettingsTabContent(
            pal = pal,
            notifHabitTime = notifHabitInput,
            notifTodoTime = notifTodoInput,
            onNotifHabitChange = onNotifHabitChange,
            onNotifTodoChange = onNotifTodoChange,
            onSaveNotif = {
                actions.onSaveNotifTimes(notifHabitInput.ifBlank { "07:00" }, notifTodoInput.ifBlank { "15:00" })
                onToastSuccess("Jadwal pengingat tersimpan")
            },
            onExportSummary = { kind, offset ->
                scope.launch {
                    val (fileName, md) = actions.onBuildSummaryMarkdown(kind, offset)
                    onShareExport(fileName, md, "text/markdown", "Export Summary")
                }
            },
            onBackupJson = {
                scope.launch {
                    val json = actions.onBuildExportJson()
                    onShareExport("dailyos-backup.json", json, "application/json", "Backup Daily OS")
                }
            },
            onRestoreJson = onRestoreJson,
            onExportCsv = {
                scope.launch {
                    val csv = actions.onExportCsv()
                    if (csv == null) {
                        onToastWarning("Belum ada habit untuk diekspor")
                    } else {
                        onShareExport("dailyos-habits.csv", csv, "text/csv", "Export CSV Daily OS")
                    }
                }
            },
            onRequestReset = { onRequestConfirm(ConfirmRequest.ResetAll) }
        )
    }
}
