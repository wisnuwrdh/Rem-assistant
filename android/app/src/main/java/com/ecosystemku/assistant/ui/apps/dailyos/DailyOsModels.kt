package com.ecosystemku.assistant.ui.apps.dailyos

import com.ecosystemku.assistant.data.local.BoundedLruCache
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NightlightRound
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.ecosystemku.assistant.data.local.DailyOsHabitEntity
import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import com.ecosystemku.assistant.data.network.DailyOsAiResult
import com.ecosystemku.assistant.data.network.DailyOsCoachMemoryDto
import com.ecosystemku.assistant.data.network.DailyOsParsedTodoDto
import com.ecosystemku.assistant.data.network.DailyOsRekomTodoDto
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

enum class DailyOsTab { HABIT, TODO, STATS, AI, SETTINGS }

enum class DailyOsTodoViewMode { LIST, CALENDAR }

data class DailyOsTodoDot(
    val priority: String,
    val done: Boolean
)

@Serializable
data class DailyOsSubTask(
    val id: String,
    val text: String
)

@Serializable
data class DailyOsHistoryLog(
    val id: String,
    val text: String = "",
    val completedAt: String = ""
)

@Serializable
data class DailyOsTodoSubtask(
    val id: String,
    val text: String,
    val done: Boolean = false
)

@Serializable
data class DailyOsHabitBackupDto(
    val id: String? = null,
    val name: String = "",
    val category: String = "General",
    val color: String = "#22C55E",
    val icon: String = "star",
    val activeDays: List<Int> = emptyList(),
    val subTasks: List<DailyOsSubTask> = emptyList(),
    val history: Map<String, JsonElement> = emptyMap(),
    val collapsed: Boolean = false,
    val archived: Boolean = false,
    val createdAt: String? = null
)

@Serializable
data class DailyOsTodoBackupDto(
    val id: String = "",
    val title: String = "",
    val priority: String = "normal",
    val deadline: String = "",
    val done: Boolean = false,
    val completedAt: String? = null,
    val subtasks: List<DailyOsTodoSubtask> = emptyList()
)

@Serializable
data class DailyOsBackupWrapperDto(
    val version: Int = 3,
    val habits: List<DailyOsHabitBackupDto> = emptyList(),
    val todos: List<DailyOsTodoBackupDto> = emptyList(),
    val totalPoints: Int = 0,
    val coachMemory: DailyOsCoachMemoryDto? = null,
    val exportedAt: String = ""
)

data class DailyOsUiState(
    val habits: List<DailyOsHabitEntity> = emptyList(),
    val todos: List<DailyOsTodoEntity> = emptyList(),
    val coachMemory: DailyOsCoachMemoryDto? = null,
    val memoryDate: String = "",
    val notifHabitTime: String = "07:00",
    val notifTodoTime: String = "15:00",
    val isDarkTheme: Boolean = false,
    val doneSectionOpen: Boolean = true
)

data class DailyOsActions(
    val onSaveHabit: suspend (
        editId: String?,
        name: String,
        category: String,
        color: String,
        icon: String,
        activeDays: List<Int>,
        subTasks: List<DailyOsSubTask>
    ) -> Unit,
    val onDeleteHabit: suspend (habitId: String) -> Unit,
    val onToggleHabitCheck: suspend (habitId: String, subId: String) -> Unit,
    val onToggleHabitCollapse: suspend (habitId: String) -> Unit,
    val onMoveHabit: suspend (habitId: String, delta: Int) -> Unit,
    val onSaveTodo: suspend (
        editId: String?,
        title: String,
        priority: String,
        deadline: String,
        subtaskTexts: List<String>
    ) -> Unit,
    val onToggleTodo: suspend (todoId: String) -> Unit,
    val onToggleTodoSubtask: suspend (todoId: String, subId: String) -> Unit,
    val onDeleteTodo: suspend (todoId: String) -> Unit,
    val onMoveTodo: suspend (todoId: String, delta: Int) -> Unit,
    val onToggleDoneSectionOpen: () -> Unit,
    val onToggleTheme: () -> Unit,
    val onClearDayHistory: suspend (dateStr: String) -> Int,
    val onSaveNotifTimes: (habitTime: String, todoTime: String) -> Unit,
    val onGetAiCoach: suspend () -> DailyOsAiResult<String>,
    val onParseSmartTodo: suspend (input: String) -> DailyOsAiResult<List<DailyOsParsedTodoDto>>,
    val onAddParsedTodos: suspend (tasks: List<DailyOsParsedTodoDto>) -> Unit,
    val onGetAiRecommendations: suspend () -> DailyOsAiResult<List<DailyOsRekomTodoDto>>,
    val onAddRecommendedTodos: suspend (tasks: List<DailyOsRekomTodoDto>) -> Unit,
    val onBuildExportJson: suspend () -> String,
    val onImportJson: suspend (raw: String) -> Result<Pair<Int, Int>>,
    val onExportCsv: suspend () -> String?,
    val onBuildSummaryMarkdown: suspend (kind: String, offset: Int) -> Pair<String, String>,
    val onResetAll: suspend () -> Unit
)

data class DailyOsIconDef(
    val key: String,
    val label: String,
    val icon: ImageVector
)

data class DailyOsHabit30Stat(
    val name: String,
    val category: String,
    val scheduledCount: Int,
    val completedCount: Int,
    val skipCount: Int,
    val completionRate: Int,
    val currentStreak: Int,
    val weakDays: List<String>
)

data class DailyOsThemePalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val border: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val accent: Color,
    val accentFg: Color,
    val urgent: Color,
    val urgentBg: Color,
    val soon: Color,
    val soonBg: Color,
    val normal: Color,
    val normalBg: Color,
    val xp: Color,
    val xpBg: Color,
    val aiBg: Color,
    val aiBorder: Color,
    val aiAccent: Color
)

object DailyOsHelpers {
    val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    val CATEGORY_PRESETS = listOf(
        "General", "Kesehatan", "Olahraga", "Produktivitas",
        "Karir & Bisnis", "Belajar", "Kreativitas", "Sosial",
        "Keuangan", "Spiritual"
    )

    val HABIT_COLORS = listOf(
        "#FFFFFF", "#1A1917", "#C0392B", "#E8735A",
        "#F59E0B", "#EAB308", "#22C55E", "#2C7A7B",
        "#3B82F6", "#6366F1", "#6B4FBB", "#A855F7",
        "#EC4899", "#F472B6", "#7C6F4A", "#64748B"
    )

    val HABIT_ICONS = listOf(
        DailyOsIconDef("star", "Default", Icons.Outlined.Star),
        DailyOsIconDef("dumbbell", "Olahraga", Icons.Outlined.FitnessCenter),
        DailyOsIconDef("book", "Baca", Icons.Outlined.Book),
        DailyOsIconDef("briefcase", "Kerja", Icons.Outlined.WorkOutline),
        DailyOsIconDef("film", "Hiburan", Icons.Outlined.Movie),
        DailyOsIconDef("apple", "Makan/Diet", Icons.Outlined.Restaurant),
        DailyOsIconDef("moon", "Tidur", Icons.Outlined.NightlightRound),
        DailyOsIconDef("feather", "Menulis", Icons.Outlined.Create),
        DailyOsIconDef("dollar", "Keuangan", Icons.Outlined.AttachMoney),
        DailyOsIconDef("gamepad", "Gaming", Icons.Outlined.SportsEsports),
        DailyOsIconDef("walk", "Jalan", Icons.AutoMirrored.Outlined.DirectionsRun),
        DailyOsIconDef("heart", "Kesehatan", Icons.Outlined.FavoriteBorder),
        DailyOsIconDef("music", "Musik", Icons.Outlined.MusicNote),
        DailyOsIconDef("coffee", "Kopi", Icons.Outlined.Coffee),
        DailyOsIconDef("sun", "Pagi", Icons.Outlined.WbSunny),
        DailyOsIconDef("target", "Target", Icons.Outlined.TrackChanges),
        DailyOsIconDef("zap", "Energi", Icons.Outlined.Bolt),
        DailyOsIconDef("droplet", "Minum Air", Icons.Outlined.WaterDrop),
        DailyOsIconDef("globe", "Bahasa", Icons.Outlined.Public),
        DailyOsIconDef("smile", "Mood", Icons.Outlined.SentimentSatisfied),
        DailyOsIconDef("phone", "Detox", Icons.Outlined.Smartphone),
        DailyOsIconDef("flame", "Semangat", Icons.Outlined.LocalFireDepartment),
        DailyOsIconDef("pencil", "Belajar", Icons.Outlined.Edit),
        DailyOsIconDef("camera", "Foto/Vlog", Icons.Outlined.CameraAlt)
    )

    val DAY_LABELS = listOf(
        1 to "Sen",
        2 to "Sel",
        3 to "Rab",
        4 to "Kam",
        5 to "Jum",
        6 to "Sab",
        0 to "Min"
    )

    private val DAY_NAMES_SHORT = arrayOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab")
    private val DAY_NAMES_FULL = arrayOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")
    private val ID_LOCALE = Locale("in", "ID")

    fun palette(isDark: Boolean): DailyOsThemePalette = if (isDark) {
        DailyOsThemePalette(
            isDark = true,
            bg = Color(0xFF0F0F0F),
            surface = Color(0xFF1A1A1A),
            surface2 = Color(0xFF222222),
            border = Color(0xFF2A2A2A),
            text = Color(0xFFF0F0F0),
            text2 = Color(0xFFA0A0A0),
            text3 = Color(0xFF606060),
            accent = Color(0xFFF0F0F0),
            accentFg = Color(0xFF0F0F0F),
            urgent = Color(0xFFE05A4A),
            urgentBg = Color(0xFF1F1210),
            soon = Color(0xFFD4922A),
            soonBg = Color(0xFF1A1508),
            normal = Color(0xFF3D9B9C),
            normalBg = Color(0xFF0A1A1A),
            xp = Color(0xFFE0E0E0),
            xpBg = Color(0xFF1E1E1E),
            aiBg = Color(0xFF0A150A),
            aiBorder = Color(0xFF1E3A1F),
            aiAccent = Color(0xFF5BA85E)
        )
    } else {
        DailyOsThemePalette(
            isDark = false,
            bg = Color(0xFFFFFFFF),
            surface = Color(0xFFFFFFFF),
            surface2 = Color(0xFFF5F5F5),
            border = Color(0xFFEBEBEB),
            text = Color(0xFF1A1917),
            text2 = Color(0xFF6B6A65),
            text3 = Color(0xFFA8A7A2),
            accent = Color(0xFF1A1917),
            accentFg = Color(0xFFFFFFFF),
            urgent = Color(0xFFC0392B),
            urgentBg = Color(0xFFFDF2F0),
            soon = Color(0xFFB7770D),
            soonBg = Color(0xFFFEF9EC),
            normal = Color(0xFF2C7A7B),
            normalBg = Color(0xFFF0F8F8),
            xp = Color(0xFF555555),
            xpBg = Color(0xFFF5F5F5),
            aiBg = Color(0xFFF0F7F0),
            aiBorder = Color(0xFFC8E0C9),
            aiAccent = Color(0xFF2C5F2E)
        )
    }

    fun iconFor(key: String?): ImageVector {
        return HABIT_ICONS.firstOrNull { it.key == key }?.icon ?: Icons.Outlined.Star
    }

    fun iconLabel(key: String?): String {
        return HABIT_ICONS.firstOrNull { it.key == key }?.label ?: "Default"
    }

    fun parseColor(hex: String?): Color {
        val clean = hex.orEmpty().trim().removePrefix("#")
        return runCatching {
            when (clean.length) {
                6 -> Color(("FF$clean").toLong(16))
                8 -> Color(clean.toLong(16))
                else -> Color(0xFF22C55E)
            }
        }.getOrDefault(Color(0xFF22C55E))
    }

    fun isDarkColor(hex: String?): Boolean {
        val clean = hex.orEmpty().trim().removePrefix("#")
        if (clean.length < 6) return false
        return runCatching {
            val r = clean.substring(0, 2).toInt(16)
            val g = clean.substring(2, 4).toInt(16)
            val b = clean.substring(4, 6).toInt(16)
            (0.299 * r + 0.587 * g + 0.114 * b) < 80
        }.getOrDefault(false)
    }

    fun isLightColor(hex: String?): Boolean {
        val clean = hex.orEmpty().trim().removePrefix("#")
        if (clean.length < 6) return false
        return runCatching {
            val r = clean.substring(0, 2).toInt(16)
            val g = clean.substring(2, 4).toInt(16)
            val b = clean.substring(4, 6).toInt(16)
            (0.299 * r + 0.587 * g + 0.114 * b) > 200
        }.getOrDefault(false)
    }

    private val fmtTopDate = DateTimeFormatter.ofPattern("EEEE, d MMMM", ID_LOCALE)
    private val fmtFullDate = DateTimeFormatter.ofPattern("d MMMM yyyy", ID_LOCALE)
    private val fmtShortDate = DateTimeFormatter.ofPattern("d MMM", ID_LOCALE)
    private val fmtMonthYear = DateTimeFormatter.ofPattern("MMMM yyyy", ID_LOCALE)
    private val fmtTrendShort = DateTimeFormatter.ofPattern("EEE d", ID_LOCALE)
    private val fmtTrendLong = fmtShortDate
    private val REGEX_NEWLINE_WS = Regex("\\s*\\n\\s*")
    private val REGEX_ISO_DATE_PREFIX = Regex("""^\d{4}-\d{2}-\d{2}.*""")

    private val activeDaysCache = BoundedLruCache<String, List<Int>>(64)
    private val subTasksCache = BoundedLruCache<String, List<DailyOsSubTask>>(64)
    private val historyCache = BoundedLruCache<String, Map<String, List<DailyOsHistoryLog>>>(128)
    private val todoSubtasksCache = BoundedLruCache<String, List<DailyOsTodoSubtask>>(64)

    fun todayStr(): String = LocalDate.now().toString()

    fun tomorrowStr(): String = LocalDate.now().plusDays(1).toString()

    fun formatTopDate(date: LocalDate = LocalDate.now()): String {
        return date.format(fmtTopDate).replaceFirstChar { it.uppercase(ID_LOCALE) }
    }

    fun formatFullDate(dateStr: String): String {
        return runCatching {
            val d = LocalDate.parse(dateStr)
            val dow = DAY_NAMES_FULL[dayOfWeekNum(d)]
            "$dow, ${d.format(fmtFullDate)}"
        }.getOrDefault(dateStr)
    }

    fun formatShortDate(dateStr: String): String {
        if (dateStr.isBlank()) return ""
        return runCatching {
            LocalDate.parse(dateStr).format(fmtShortDate)
        }.getOrDefault(dateStr)
    }

    fun formatMonthYear(ym: YearMonth): String {
        return ym.atDay(1).format(fmtMonthYear).replaceFirstChar { it.uppercase(ID_LOCALE) }
    }

    fun dayOfWeekNum(d: LocalDate): Int {
        // 0=Minggu .. 6=Sabtu matching JS Date.getDay()
        return if (d.dayOfWeek == DayOfWeek.SUNDAY) 0 else d.dayOfWeek.value
    }

    fun dayShortLabel(dayNum: Int): String = DAY_NAMES_SHORT.getOrElse(dayNum) { "Min" }

    fun isOverdue(deadline: String, today: String = todayStr()): Boolean {
        if (deadline.isBlank()) return false
        return deadline < today
    }

    private fun priorityRank(priority: String): Int = when (priority) {
        "urgent" -> 0
        "soon" -> 1
        else -> 2
    }

    fun todosForDate(todos: List<DailyOsTodoEntity>, dateStr: String): List<DailyOsTodoEntity> {
        val clean = dateStr.trim()
        if (clean.isEmpty()) return emptyList()
        return todos
            .filter { it.deadline.trim() == clean }
            .sortedWith(compareBy<DailyOsTodoEntity>({ it.done }, { priorityRank(it.priority) }, { it.sortOrder }))
    }

    fun unscheduledActiveTodos(todos: List<DailyOsTodoEntity>): List<DailyOsTodoEntity> {
        return todos
            .filter { !it.done && it.deadline.isBlank() }
            .sortedWith(compareBy<DailyOsTodoEntity>({ priorityRank(it.priority) }, { it.sortOrder }))
    }

    fun todoCalendarDots(
        todos: List<DailyOsTodoEntity>,
        dateStr: String,
        maxDots: Int = 3
    ): List<DailyOsTodoDot> {
        if (maxDots <= 0) return emptyList()
        return todosForDate(todos, dateStr)
            .take(maxDots)
            .map { DailyOsTodoDot(priority = it.priority, done = it.done) }
    }

    fun parseActiveDays(raw: String): List<Int> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return activeDaysCache.getOrPut(raw) {
            runCatching {
                json.decodeFromString<List<Int>>(raw).filter { it in 0..6 }.distinct()
            }.getOrDefault(emptyList())
        }
    }

    fun encodeActiveDays(days: List<Int>): String = json.encodeToString(days.filter { it in 0..6 }.distinct())

    fun parseSubTasks(raw: String): List<DailyOsSubTask> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return subTasksCache.getOrPut(raw) {
            runCatching { json.decodeFromString<List<DailyOsSubTask>>(raw) }.getOrDefault(emptyList())
        }
    }

    fun encodeSubTasks(subs: List<DailyOsSubTask>): String = json.encodeToString(subs)

    fun parseHistory(raw: String): Map<String, List<DailyOsHistoryLog>> {
        if (raw.isBlank() || raw == "{}") return emptyMap()
        return historyCache.getOrPut(raw) {
            runCatching {
                val obj = json.parseToJsonElement(raw).jsonObject
                obj.mapValues { (_, arrEl) ->
                    val arr = arrEl as? JsonArray ?: return@mapValues emptyList()
                    arr.mapNotNull { item ->
                        when (item) {
                            is JsonPrimitive -> DailyOsHistoryLog(id = item.content)
                            is JsonObject -> {
                                val id = item["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                                val txt = item["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                val comp = item["completedAt"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                DailyOsHistoryLog(id = id, text = txt, completedAt = comp)
                            }
                            else -> null
                        }
                    }
                }
            }.getOrDefault(emptyMap())
        }
    }

    fun encodeHistory(history: Map<String, List<DailyOsHistoryLog>>): String = json.encodeToString(history)

    fun parseTodoSubtasks(raw: String): List<DailyOsTodoSubtask> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return todoSubtasksCache.getOrPut(raw) {
            runCatching { json.decodeFromString<List<DailyOsTodoSubtask>>(raw) }.getOrDefault(emptyList())
        }
    }

    fun encodeTodoSubtasks(subs: List<DailyOsTodoSubtask>): String = json.encodeToString(subs)

    /** Cocokkan item checklist habit berdasarkan id, teks persis, lalu teks parsial (case-insensitive). */
    fun findHabitSubTask(subs: List<DailyOsSubTask>, item: String): DailyOsSubTask? {
        val q = item.trim()
        if (q.isEmpty()) return null
        return subs.firstOrNull { it.id.equals(q, ignoreCase = true) }
            ?: subs.firstOrNull { it.text.equals(q, ignoreCase = true) }
            ?: subs.firstOrNull { it.text.contains(q, ignoreCase = true) }
    }

    /** Cocokkan sub-task to-do berdasarkan id, teks persis, lalu teks parsial (case-insensitive). */
    fun findTodoSubtask(subs: List<DailyOsTodoSubtask>, item: String): DailyOsTodoSubtask? {
        val q = item.trim()
        if (q.isEmpty()) return null
        return subs.firstOrNull { it.id.equals(q, ignoreCase = true) }
            ?: subs.firstOrNull { it.text.equals(q, ignoreCase = true) }
            ?: subs.firstOrNull { it.text.contains(q, ignoreCase = true) }
    }

    /**
     * Ringkasan checklist habit untuk konteks Rem, mis. `[sub_1] Minum air ✓; [sub_2] Jalan kaki ✗`.
     * Habit tanpa sub-task mengembalikan string kosong.
     */
    fun formatHabitChecklist(subs: List<DailyOsSubTask>, todayLogs: List<DailyOsHistoryLog>): String {
        if (subs.isEmpty()) return ""
        val doneIds = todayLogs.map { it.id }.toSet()
        return subs.joinToString("; ") { s -> "[${s.id}] ${s.text} ${if (s.id in doneIds) "✓" else "✗"}" }
    }

    /** Ringkasan checklist to-do untuk konteks Rem. To-do tanpa sub-task mengembalikan string kosong. */
    fun formatTodoChecklist(subs: List<DailyOsTodoSubtask>): String {
        if (subs.isEmpty()) return ""
        return subs.joinToString("; ") { s -> "[${s.id}] ${s.text} ${if (s.done) "✓" else "✗"}" }
    }

    /**
     * Label status habit hari ini untuk konteks Rem. "Selesai penuh" hanya jika semua item checklist
     * tercentang (habit tanpa sub-task dianggap 1 item), konsisten dengan [calculateTodayProgress].
     */
    fun habitTodayStatus(subs: List<DailyOsSubTask>, todayLogs: List<DailyOsHistoryLog>, scheduledToday: Boolean): String {
        val total = if (subs.isEmpty()) 1 else subs.size
        val done = todayLogs.size
        return when {
            done >= total -> "selesai penuh hari ini"
            done > 0 -> "sebagian hari ini ($done/$total)"
            !scheduledToday -> "tidak terjadwal hari ini"
            else -> "belum hari ini"
        }
    }

    private fun parseActiveDaysSet(raw: String): Set<Int> {
        val list = parseActiveDays(raw)
        return if (list.isEmpty()) emptySet() else list.toSet()
    }

    private fun earliestValidLogDate(history: Map<String, List<DailyOsHistoryLog>>): LocalDate? {
        var earliest: LocalDate? = null
        for ((dateKey, logs) in history) {
            if (logs.isEmpty()) continue
            if (dateKey.length != 10 || !REGEX_ISO_DATE_PREFIX.matches(dateKey)) continue
            val parsed = runCatching { LocalDate.parse(dateKey) }.getOrNull() ?: continue
            if (earliest == null || parsed.isBefore(earliest)) earliest = parsed
        }
        return earliest
    }

    fun isHabitScheduled(activeDays: Set<Int>, dayOfWeek: Int): Boolean {
        return activeDays.isEmpty() || dayOfWeek in activeDays
    }

    fun isHabitScheduled(habit: DailyOsHabitEntity, date: LocalDate): Boolean {
        val activeDays = parseActiveDays(habit.activeDaysJson)
        if (activeDays.isEmpty()) return true
        return dayOfWeekNum(date) in activeDays
    }

    fun isHabitScheduled(habit: DailyOsHabitEntity, dateStr: String): Boolean {
        val d = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: return true
        return isHabitScheduled(habit, d)
    }

    fun recalculateXp(habits: List<DailyOsHabitEntity>): Int {
        var total = 0
        habits.forEach { h ->
            parseHistory(h.historyJson).values.forEach { list ->
                total += list.size * 10
            }
        }
        return total
    }

    private fun calculateHabitStreakParsed(
        history: Map<String, List<DailyOsHistoryLog>>,
        activeDays: Set<Int>,
        todayDate: LocalDate
    ): Int {
        val earliestLogDate = earliestValidLogDate(history) ?: return 0
        var streak = 0
        var cur = todayDate
        for (i in 0 until 365) {
            if (cur.isBefore(earliestLogDate)) return streak
            val logs = history[cur.toString()]
            when {
                !logs.isNullOrEmpty() -> {
                    streak++
                    cur = cur.minusDays(1)
                }
                i == 0 -> cur = cur.minusDays(1)
                !isHabitScheduled(activeDays, dayOfWeekNum(cur)) -> cur = cur.minusDays(1)
                else -> return streak
            }
        }
        return streak
    }

    fun calculateHabitStreak(habit: DailyOsHabitEntity, today: String = todayStr()): Int {
        val history = parseHistory(habit.historyJson)
        if (history.isEmpty()) return 0
        val activeDays = parseActiveDaysSet(habit.activeDaysJson)
        val todayDate = LocalDate.parse(today)
        return calculateHabitStreakParsed(history, activeDays, todayDate)
    }

    fun calculateOverallStreak(habits: List<DailyOsHabitEntity>, today: String = todayStr()): Int {
        if (habits.isEmpty()) return 0
        val activeData = habits.mapNotNull { h ->
            if (h.archived) null else parseActiveDaysSet(h.activeDaysJson) to parseHistory(h.historyJson)
        }
        if (activeData.isEmpty()) return 0
        var earliestLogDate: LocalDate? = null
        for ((_, hist) in activeData) {
            val d = earliestValidLogDate(hist) ?: continue
            if (earliestLogDate == null || d.isBefore(earliestLogDate)) earliestLogDate = d
        }
        val minDate = earliestLogDate ?: return 0
        val todayDate = LocalDate.parse(today)
        var streak = 0
        var cur = todayDate
        for (i in 0 until 3650) {
            if (cur.isBefore(minDate)) return streak
            val ds = cur.toString()
            val dow = dayOfWeekNum(cur)
            var hasScheduled = false
            var hasActivity = false
            for ((activeDays, hist) in activeData) {
                if (!isHabitScheduled(activeDays, dow)) continue
                hasScheduled = true
                if (!hist[ds].isNullOrEmpty()) {
                    hasActivity = true
                    break
                }
            }
            when {
                hasActivity -> streak++
                i == 0 -> Unit
                !hasScheduled -> Unit
                else -> return streak
            }
            cur = cur.minusDays(1)
        }
        return streak
    }

    /** Returns (doneSlots, totalSlots, pct, completedHabitCount, scheduledHabitCount) */
    fun calculateTodayProgress(habits: List<DailyOsHabitEntity>, today: String = todayStr()): IntArray {
        val activeHabits = habits.filter { !it.archived }
        var doneSlots = 0
        var totalSlots = 0
        var completedHabits = 0
        var scheduledHabits = 0
        activeHabits.forEach { h ->
            if (!isHabitScheduled(h, today)) return@forEach
            scheduledHabits++
            val subs = parseSubTasks(h.subTasksJson)
            val tc = if (subs.isNotEmpty()) subs.size else 1
            val hist = parseHistory(h.historyJson)[today].orEmpty()
            val done = hist.size
            totalSlots += tc
            doneSlots += done.coerceAtMost(tc)
            if (done >= tc) completedHabits++
        }
        val pct = if (totalSlots == 0) 0 else ((doneSlots.toDouble() / totalSlots.toDouble()) * 100.0).roundToInt()
        return intArrayOf(doneSlots, totalSlots, pct, completedHabits, scheduledHabits)
    }

    fun calculate7DayAvgPct(habits: List<DailyOsHabitEntity>, today: String = todayStr()): Int {
        if (habits.isEmpty()) return 0
        val parsed = habits.mapNotNull { h ->
            if (h.archived) null else {
                val activeDays = parseActiveDaysSet(h.activeDaysJson)
                val subs = parseSubTasks(h.subTasksJson)
                val slots = if (subs.isNotEmpty()) subs.size else 1
                Triple(activeDays, slots, parseHistory(h.historyJson))
            }
        }
        if (parsed.isEmpty()) return 0
        val todayDate = LocalDate.parse(today)
        var total = 0
        var done = 0
        for (i in 0 until 7) {
            val d = todayDate.minusDays(i.toLong())
            val ds = d.toString()
            val dow = dayOfWeekNum(d)
            for ((activeDays, slots, hist) in parsed) {
                if (!isHabitScheduled(activeDays, dow)) continue
                total += slots
                done += hist[ds]?.size ?: 0
            }
        }
        return if (total == 0) 0 else ((done.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceAtMost(100)
    }

    fun calculateTrendPoints(habits: List<DailyOsHabitEntity>, rangeDays: Int, today: String = todayStr()): List<Pair<String, Int>> {
        val parsed = habits.mapNotNull { h ->
            if (h.archived) null else {
                val activeDays = parseActiveDaysSet(h.activeDaysJson)
                val subs = parseSubTasks(h.subTasksJson)
                Triple(activeDays, if (subs.isNotEmpty()) subs.size else 1, parseHistory(h.historyJson))
            }
        }
        val todayDate = LocalDate.parse(today)
        val lblFmt = if (rangeDays <= 30) fmtTrendShort else fmtTrendLong
        return (rangeDays - 1 downTo 0).map { offset ->
            val d = todayDate.minusDays(offset.toLong())
            val ds = d.toString()
            val dow = dayOfWeekNum(d)
            var dt = 0
            var dd = 0
            for ((activeDays, slots, hist) in parsed) {
                if (!isHabitScheduled(activeDays, dow)) continue
                dt += slots
                dd += hist[ds]?.size ?: 0
            }
            val pct = if (dt == 0) 0 else ((dd.toDouble() / dt.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
            d.format(lblFmt) to pct
        }
    }

    fun getHabitStats30Days(habits: List<DailyOsHabitEntity>, today: String = todayStr()): List<DailyOsHabit30Stat> {
        if (habits.isEmpty()) return emptyList()
        val todayDate = LocalDate.parse(today)
        return habits.mapNotNull { h ->
            if (h.archived) return@mapNotNull null
            val activeDays = parseActiveDaysSet(h.activeDaysJson)
            val hist = parseHistory(h.historyJson)
            val subs = parseSubTasks(h.subTasksJson)
            val totalSlots = if (subs.isNotEmpty()) subs.size else 1
            var scheduledCount = 0
            var completedCount = 0
            var skipCount = 0
            val schedByDay = IntArray(7)
            val skipByDay = IntArray(7)

            for (i in 0 until 30) {
                val d = todayDate.minusDays(i.toLong())
                val dow = dayOfWeekNum(d)
                if (!isHabitScheduled(activeDays, dow)) continue
                scheduledCount++
                schedByDay[dow]++
                val logCount = hist[d.toString()]?.size ?: 0
                if (logCount >= totalSlots) {
                    completedCount++
                } else if (i != 0) {
                    skipCount++
                    skipByDay[dow]++
                }
            }
            val rate = if (scheduledCount == 0) 0 else ((completedCount.toDouble() / scheduledCount) * 100.0).roundToInt()
            val streak = calculateHabitStreakParsed(hist, activeDays, todayDate)

            val weakDays = (0 until 7).mapNotNull { dow ->
                val total = schedByDay[dow]
                if (total >= 3 && ((skipByDay[dow].toDouble() / total) * 100.0).roundToInt() >= 50) {
                    DAY_NAMES_FULL[dow]
                } else null
            }

            DailyOsHabit30Stat(
                name = h.name,
                category = h.category.ifBlank { "General" },
                scheduledCount = scheduledCount,
                completedCount = completedCount,
                skipCount = skipCount,
                completionRate = rate,
                currentStreak = streak,
                weakDays = weakDays
            )
        }
    }

    fun buildSummaryMarkdown(
        habits: List<DailyOsHabitEntity>,
        todos: List<DailyOsTodoEntity>,
        kind: String, // "week" | "month"
        offset: Int,
        today: String = todayStr()
    ): Pair<String, String> {
        val isWeek = kind == "week"
        val now = LocalDate.parse(today)
        val (startDate, endDate) = if (isWeek) {
            val dowFromMon = (now.dayOfWeek.value - 1).toLong()
            val start = now.minusDays(dowFromMon + (offset * 7L))
            start to start.plusDays(6)
        } else {
            val ym = YearMonth.from(now).minusMonths(offset.toLong())
            ym.atDay(1) to ym.atEndOfMonth()
        }

        val dateEntries = mutableListOf<Pair<LocalDate, String>>()
        val dateByStr = mutableMapOf<String, LocalDate>()
        var cursor = startDate
        while (!cursor.isAfter(endDate)) {
            val ds = cursor.toString()
            dateEntries.add(cursor to ds)
            dateByStr[ds] = cursor
            cursor = cursor.plusDays(1)
        }

        val periodLabel = if (isWeek) {
            "${startDate.format(fmtShortDate)} – ${endDate.format(fmtShortDate)} ${endDate.year}"
        } else {
            formatMonthYear(YearMonth.from(startDate))
        }

        val pctOf = { d: Int, t: Int -> if (t == 0) "–" else "${((d.toDouble() / t) * 100.0).roundToInt()}%" }
        val cellSafe = { s: String -> s.replace("|", "\\|").replace(REGEX_NEWLINE_WS, " ") }

        data class DayCell(val ds: String, val date: LocalDate, val status: String, val done: Int = 0, val slots: Int = 0)
        data class HabitAnalysis(
            val habit: DailyOsHabitEntity,
            val days: List<DayCell>,
            val scheduled: Int,
            val full: Int,
            val partial: Int,
            val miss: Int,
            val slotsDone: Int,
            val slotsTotal: Int
        )

        val rows = habits.mapNotNull { h ->
            if (h.archived) return@mapNotNull null
            val activeDays = parseActiveDaysSet(h.activeDaysJson)
            val subs = parseSubTasks(h.subTasksJson)
            val slots = if (subs.isNotEmpty()) subs.size else 1
            val hist = parseHistory(h.historyJson)
            val startFrom = h.createdAt.ifBlank {
                hist.entries.asSequence()
                    .filter { it.value.isNotEmpty() }
                    .map { it.key }
                    .minOrNull() ?: "0000-00-00"
            }
            var scheduled = 0; var full = 0; var partial = 0; var miss = 0; var sDone = 0; var sTotal = 0
            val cells = dateEntries.map { (date, ds) ->
                when {
                    ds > today -> DayCell(ds, date, "future")
                    ds < startFrom || !isHabitScheduled(activeDays, dayOfWeekNum(date)) -> DayCell(ds, date, "off")
                    else -> {
                        val d = (hist[ds]?.size ?: 0).coerceAtMost(slots)
                        val st = when {
                            d >= slots -> "full"
                            d > 0 -> "partial"
                            else -> "miss"
                        }
                        scheduled++
                        when (st) {
                            "full" -> full++
                            "partial" -> partial++
                            "miss" -> miss++
                        }
                        sDone += d; sTotal += slots
                        DayCell(ds, date, st, d, slots)
                    }
                }
            }
            if (scheduled > 0) HabitAnalysis(h, cells, scheduled, full, partial, miss, sDone, sTotal) else null
        }

        val totDone = rows.sumOf { it.slotsDone }
        val totTotal = rows.sumOf { it.slotsTotal }
        val totFull = rows.sumOf { it.full }
        val totPartial = rows.sumOf { it.partial }
        val totMiss = rows.sumOf { it.miss }
        val totDays = rows.sumOf { it.scheduled }

        val startStr = startDate.toString()
        val endStr = endDate.toString()

        data class DoneTodo(val t: DailyOsTodoEntity, val ds: String)
        val doneTodos = todos.filter { it.done && !it.completedAt.isNullOrBlank() }
            .mapNotNull { t ->
                val rawComp = t.completedAt.orEmpty()
                val ds = runCatching {
                    Instant.parse(rawComp).atZone(ZoneId.systemDefault()).toLocalDate().toString()
                }.getOrElse {
                    if (REGEX_ISO_DATE_PREFIX.matches(rawComp)) rawComp.take(10) else return@mapNotNull null
                }
                if (ds in startStr..endStr) DoneTodo(t, ds) else null
            }
            .sortedWith(compareBy<DoneTodo> { it.ds }.thenBy { it.t.completedAt.orEmpty() })

        val noDateCount = todos.count { it.done && it.completedAt.isNullOrBlank() }
        val withDeadline = doneTodos.filter { it.t.deadline.isNotBlank() }
        val onTime = withDeadline.count { it.ds <= it.t.deadline }

        val lines = mutableListOf<String>()
        lines.add("# ${if (isWeek) "Summary Mingguan" else "Summary Bulanan"} — $periodLabel")
        lines.add("")
        lines.add("> **Periode:** ${startDate.format(fmtFullDate)} → ${endDate.format(fmtFullDate)}  ")
        lines.add("> **Dibuat:** ${LocalDate.now().format(fmtFullDate)}")
        if (endStr >= today && startStr <= today) {
            lines.add("> _Periode masih berjalan — data dihitung sampai ${now.format(fmtFullDate)}._")
        }
        lines.add("")
        lines.add("## 📊 Ringkasan")
        lines.add("")
        lines.add("| Metrik | Hasil |")
        lines.add("|---|---|")
        lines.add("| Capaian habit | **${pctOf(totDone, totTotal)}** ($totDone dari $totTotal aktivitas) |")
        lines.add("| Hari-habit selesai penuh | $totFull dari $totDays |")
        lines.add("| Hari-habit sebagian | $totPartial |")
        lines.add("| Hari-habit belum selesai | $totMiss |")
        lines.add("| To-do selesai | **${doneTodos.size}** task |")
        if (withDeadline.isNotEmpty()) {
            lines.add("| To-do tepat waktu | $onTime dari ${withDeadline.size} yang punya deadline |")
        }
        lines.add("")
        lines.add("## ✅ Habit")
        lines.add("")
        if (rows.isEmpty()) {
            lines.add("_Tidak ada habit terjadwal pada periode ini._")
            lines.add("")
        } else {
            val sym = mapOf("full" to "✅", "partial" to "🔸", "miss" to "❌", "off" to "➖", "future" to "·")
            if (isWeek) {
                val head = dateEntries.map { (d, _) ->
                    "${DAY_NAMES_SHORT[dayOfWeekNum(d)]} ${d.dayOfMonth}"
                }
                lines.add("| Habit | ${head.joinToString(" | ")} | Capaian |")
                lines.add("|---|${dateEntries.joinToString("|") { ":-:" }}|:-:|")
                rows.forEach { r ->
                    lines.add("| ${cellSafe(r.habit.name)} | ${r.days.joinToString(" | ") { sym[it.status] ?: "·" }} | ${pctOf(r.slotsDone, r.slotsTotal)} |")
                }
            } else {
                lines.add("| Habit | Terjadwal | Selesai penuh | Sebagian | Belum | Capaian |")
                lines.add("|---|:-:|:-:|:-:|:-:|:-:|")
                rows.forEach { r ->
                    lines.add("| ${cellSafe(r.habit.name)} | ${r.scheduled} | ${r.full} | ${r.partial} | ${r.miss} | ${pctOf(r.slotsDone, r.slotsTotal)} |")
                }
            }
            lines.add("")
            lines.add("_✅ selesai penuh · 🔸 sebagian · ❌ belum · ➖ tidak dijadwalkan · `·` belum tiba_")
            lines.add("")
            lines.add("### Habit yang belum selesai")
            lines.add("")
            var anyGap = false
            rows.forEach { r ->
                val lbl = { d: LocalDate ->
                    if (isWeek) "${DAY_NAMES_SHORT[dayOfWeekNum(d)]} ${d.dayOfMonth}" else d.dayOfMonth.toString()
                }
                val miss = r.days.filter { it.status == "miss" }.map { lbl(it.date) }
                val part = r.days.filter { it.status == "partial" }.map { lbl(it.date) }
                if (miss.isNotEmpty() || part.isNotEmpty()) {
                    anyGap = true
                    val parts = buildList {
                        if (miss.isNotEmpty()) add("belum: ${if (isWeek) "" else "tgl "}${miss.joinToString(", ")}")
                        if (part.isNotEmpty()) add("sebagian: ${if (isWeek) "" else "tgl "}${part.joinToString(", ")}")
                    }
                    lines.add("- **${r.habit.name}** — ${parts.joinToString(" · ")}")
                }
            }
            if (!anyGap) lines.add("Semua habit terjadwal selesai penuh. 🎉")
            lines.add("")
        }

        if (!isWeek) {
            val chunks = mutableListOf<MutableList<Pair<LocalDate, String>>>()
            dateEntries.forEach { entry ->
                if (chunks.isEmpty() || entry.first.dayOfWeek == DayOfWeek.MONDAY) chunks.add(mutableListOf())
                chunks.last().add(entry)
            }
            lines.add("## 📈 Tren per Minggu")
            lines.add("")
            lines.add("| Minggu | Rentang | Capaian habit | To-do selesai |")
            lines.add("|---|---|:-:|:-:|")
            chunks.forEachIndexed { i, c ->
                val cStart = c.first().second
                val cEnd = c.last().second
                var d = 0; var t = 0
                rows.forEach { r ->
                    r.days.forEach { day ->
                        if (day.ds in cStart..cEnd && day.slots > 0) {
                            d += day.done; t += day.slots
                        }
                    }
                }
                val td = doneTodos.count { it.ds in cStart..cEnd }
                lines.add("| ${i + 1} | ${c.first().first.format(fmtShortDate)} – ${c.last().first.format(fmtShortDate)} | ${pctOf(d, t)} | $td |")
            }
            lines.add("")
        }

        lines.add("## 📝 To-Do Selesai")
        lines.add("")
        if (doneTodos.isEmpty()) {
            lines.add("_Belum ada to-do yang diselesaikan pada periode ini._")
        } else {
            var lastDs: String? = null
            doneTodos.forEach { (t, ds) ->
                if (ds != lastDs) {
                    if (lastDs != null) lines.add("")
                    val d = dateByStr[ds] ?: LocalDate.parse(ds)
                    lines.add("**${DAY_NAMES_FULL[dayOfWeekNum(d)]}, ${d.format(fmtShortDate)}**")
                    lines.add("")
                    lastDs = ds
                }
                val subs = parseTodoSubtasks(t.subtasksJson)
                val meta = buildList {
                    if (subs.isNotEmpty()) add("${subs.count { it.done }}/${subs.size} subtask")
                    if (t.deadline.isNotBlank()) add("deadline ${formatShortDate(t.deadline)} — ${if (ds <= t.deadline) "tepat waktu" else "terlambat"}")
                }
                lines.add("- [x] ${t.title}${if (meta.isNotEmpty()) " _(${meta.joinToString(" · ")})_" else ""}")
            }
        }
        lines.add("")
        lines.add("## 🧭 Evaluasi Diri")
        lines.add("")
        lines.add("_Isi saat sesi review akhir pekan._")
        lines.add("")
        lines.add("- **Yang berjalan baik:** ")
        lines.add("- **Yang belum berjalan / hambatan:** ")
        lines.add("- **Pelajaran:** ")
        lines.add("- **Fokus ${if (isWeek) "minggu" else "bulan"} depan:** ")
        lines.add("")
        lines.add("---")
        val footNotes = buildList {
            add("Habit dihitung sejak dibuat (atau sejak aktivitas pertama untuk habit lama); habit yang diarsipkan tidak disertakan.")
            if (noDateCount > 0) add("$noDateCount to-do lama yang selesai tanpa tanggal tercatat tidak ikut dihitung.")
        }
        lines.add("_${footNotes.joinToString(" ")}_")
        lines.add("")

        val fileName = if (isWeek) {
            "summary-mingguan_${startStr}_$endStr.md"
        } else {
            "summary-bulanan_${startStr.take(7)}.md"
        }
        return fileName to lines.joinToString("\n")
    }

    fun buildCsvExport(habits: List<DailyOsHabitEntity>): String? {
        val activeHabits = habits.filter { !it.archived }
        if (activeHabits.isEmpty()) return null
        val sb = StringBuilder("Tanggal,Habit,Selesai,Total,Persentase\n")
        val allDates = sortedSetOf<String>()
        val histMap = activeHabits.associate { it.id to parseHistory(it.historyJson) }
        histMap.values.forEach { map -> allDates.addAll(map.keys) }
        allDates.forEach { ds ->
            activeHabits.forEach { h ->
                val subs = parseSubTasks(h.subTasksJson)
                val tc = if (subs.isNotEmpty()) subs.size else 1
                val done = histMap[h.id]?.get(ds)?.size ?: 0
                val pct = if (tc == 0) 0 else ((done.toDouble() / tc) * 100.0).roundToInt()
                sb.append("\"$ds\",\"${h.name.replace("\"", "\"\"")}\",\"$done\",\"$tc\",\"$pct%\"\n")
            }
        }
        return sb.toString()
    }

    fun buildBackupJson(
        habits: List<DailyOsHabitEntity>,
        todos: List<DailyOsTodoEntity>,
        coachMemory: DailyOsCoachMemoryDto?
    ): String {
        val hDtos = habits.map { h ->
            val histRaw = parseHistory(h.historyJson).mapValues { (_, list) ->
                JsonArray(list.map { item ->
                    JsonObject(
                        mapOf(
                            "id" to JsonPrimitive(item.id),
                            "text" to JsonPrimitive(item.text),
                            "completedAt" to JsonPrimitive(item.completedAt)
                        )
                    )
                })
            }
            DailyOsHabitBackupDto(
                id = h.id,
                name = h.name,
                category = h.category,
                color = h.color,
                icon = h.icon,
                activeDays = parseActiveDays(h.activeDaysJson),
                subTasks = parseSubTasks(h.subTasksJson),
                history = histRaw,
                collapsed = h.collapsed,
                archived = h.archived,
                createdAt = h.createdAt
            )
        }
        val tDtos = todos.map { t ->
            DailyOsTodoBackupDto(
                id = t.id,
                title = t.title,
                priority = t.priority,
                deadline = t.deadline,
                done = t.done,
                completedAt = t.completedAt,
                subtasks = parseTodoSubtasks(t.subtasksJson)
            )
        }
        val wrapper = DailyOsBackupWrapperDto(
            version = 3,
            habits = hDtos,
            todos = tDtos,
            totalPoints = recalculateXp(habits),
            coachMemory = coachMemory,
            exportedAt = Instant.now().toString()
        )
        return json.encodeToString(wrapper)
    }

    fun parseBackupJson(raw: String): Triple<List<DailyOsHabitEntity>, List<DailyOsTodoEntity>, DailyOsCoachMemoryDto?> {
        val wrapper = json.decodeFromString<DailyOsBackupWrapperDto>(raw.trim())
        val baseTs = System.currentTimeMillis()
        val habits = wrapper.habits.mapIndexed { i, dto ->
            val subTasks = dto.subTasks
            val histParsed = dto.history.mapValues { (_, arrEl) ->
                val arr = arrEl as? JsonArray ?: return@mapValues emptyList()
                arr.mapNotNull { entry ->
                    when (entry) {
                        is JsonPrimitive -> {
                            val sid = entry.content
                            val txt = if (sid == "main") dto.name else subTasks.firstOrNull { it.id == sid }?.text ?: sid
                            DailyOsHistoryLog(id = sid, text = txt)
                        }
                        is JsonObject -> {
                            val sid = entry["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                            val txt = entry["text"]?.jsonPrimitive?.contentOrNull
                                ?: (if (sid == "main") dto.name else subTasks.firstOrNull { it.id == sid }?.text ?: sid)
                            val comp = entry["completedAt"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            DailyOsHistoryLog(id = sid, text = txt, completedAt = comp)
                        }
                        else -> null
                    }
                }
            }
            DailyOsHabitEntity(
                id = dto.id?.takeIf { it.isNotBlank() } ?: "hab_${baseTs}_$i",
                name = dto.name.ifBlank { "Habit" },
                category = dto.category.ifBlank { "General" },
                color = dto.color.ifBlank { "#1A1917" },
                icon = dto.icon.ifBlank { "star" },
                activeDaysJson = encodeActiveDays(dto.activeDays),
                subTasksJson = encodeSubTasks(subTasks),
                historyJson = encodeHistory(histParsed),
                collapsed = dto.collapsed,
                archived = dto.archived,
                createdAt = dto.createdAt ?: todayStr(),
                sortOrder = i
            )
        }
        val todos = wrapper.todos.mapIndexed { i, t ->
            DailyOsTodoEntity(
                id = t.id.ifBlank { "todo_${baseTs}_$i" },
                title = t.title.ifBlank { "Task" },
                priority = t.priority.ifBlank { "normal" },
                deadline = t.deadline,
                done = t.done,
                completedAt = t.completedAt,
                subtasksJson = encodeTodoSubtasks(t.subtasks),
                sortOrder = i
            )
        }
        return Triple(habits, todos, wrapper.coachMemory)
    }
}
