package com.ecosystemku.assistant.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.view.View
import android.widget.RemoteViews
import com.ecosystemku.assistant.MainActivity
import com.ecosystemku.assistant.R
import com.ecosystemku.assistant.data.audio.AmbientPlaybackController
import com.ecosystemku.assistant.data.audio.AmbientPresets
import com.ecosystemku.assistant.data.local.AssistantDatabase
import com.ecosystemku.assistant.data.local.DailyOsHabitEntity
import com.ecosystemku.assistant.notifications.DailyOsNotificationHelper
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Builds and pushes native RemoteViews updates for all 6 Rem Home Screen widgets.
 *
 * Optional static cutout drawables (`widget_rem_calm`, `widget_rem_done`,
 * `widget_rem_sleepy`, `widget_rem_focus`) are looked up dynamically from
 * `res/drawable-nodpi/` so the app compiles and renders cleanly both with and
 * without the cutout assets installed, with zero base64 or Live2D overhead.
 */
object RemWidgetUpdater {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ID_LOCALE = Locale("in", "ID")
    private val PLANNER_DATE_FMT = DateTimeFormatter.ofPattern("EEEE, d MMM", ID_LOCALE)

    fun refreshAll(context: Context) {
        val app = context.applicationContext
        refreshPlanner(app)
        refreshClock(app)
        refreshDock(app)
        refreshBalance(app)
        refreshRhythm(app)
        refreshFocus(app)
    }

    fun refreshDailyOs(context: Context) {
        val app = context.applicationContext
        refreshPlanner(app)
        refreshClock(app)
        refreshRhythm(app)
        refreshFocus(app)
    }

    fun refreshAmbient(context: Context) {
        val app = context.applicationContext
        refreshDock(app)
        refreshFocus(app)
    }

    fun refreshPlanner(context: Context, specificIds: IntArray? = null) {
        val app = context.applicationContext
        val ids = resolveIds(app, RemPlannerWidgetProvider::class.java, specificIds)
        if (ids.isEmpty()) return
        scope.launch {
            runCatching {
                val db = AssistantDatabase.getInstance(app)
                val habits = db.dailyOsDao().getAllHabits()
                val views = buildPlannerViews(app, habits)
                pushViews(app, ids, views)
            }
        }
    }

    fun refreshClock(context: Context, specificIds: IntArray? = null) {
        val app = context.applicationContext
        val ids = resolveIds(app, RemClockWidgetProvider::class.java, specificIds)
        if (ids.isEmpty()) return
        scope.launch {
            runCatching {
                val db = AssistantDatabase.getInstance(app)
                val habits = db.dailyOsDao().getAllHabits()
                val views = buildClockViews(app, habits)
                pushViews(app, ids, views)
            }
        }
    }

    fun refreshDock(context: Context, specificIds: IntArray? = null) {
        val app = context.applicationContext
        val ids = resolveIds(app, RemDockWidgetProvider::class.java, specificIds)
        if (ids.isEmpty()) return
        val views = buildDockViews(app)
        pushViews(app, ids, views)
    }

    fun refreshBalance(context: Context, specificIds: IntArray? = null) {
        val app = context.applicationContext
        val ids = resolveIds(app, RemBalanceWidgetProvider::class.java, specificIds)
        if (ids.isEmpty()) return
        scope.launch {
            runCatching {
                val views = buildBalanceViews(app)
                pushViews(app, ids, views)
            }
        }
    }

    fun refreshRhythm(context: Context, specificIds: IntArray? = null) {
        val app = context.applicationContext
        val ids = resolveIds(app, RemRhythmWidgetProvider::class.java, specificIds)
        if (ids.isEmpty()) return
        scope.launch {
            runCatching {
                val db = AssistantDatabase.getInstance(app)
                val habits = db.dailyOsDao().getAllHabits()
                val latestKronik = db.kronikDao().getVisibleEntries(limit = 1).firstOrNull()
                val views = buildRhythmViews(app, habits, latestKronik?.moodStatus, latestKronik?.title)
                pushViews(app, ids, views)
            }
        }
    }

    fun refreshFocus(context: Context, specificIds: IntArray? = null) {
        val app = context.applicationContext
        val ids = resolveIds(app, RemFocusWidgetProvider::class.java, specificIds)
        if (ids.isEmpty()) return
        scope.launch {
            runCatching {
                val db = AssistantDatabase.getInstance(app)
                val todos = db.dailyOsDao().getAllTodos()
                val views = buildFocusViews(app, todos)
                pushViews(app, ids, views)
            }
        }
    }

    private fun buildPlannerViews(
        context: Context,
        habits: List<DailyOsHabitEntity>
    ): RemoteViews {
        val theme = RemWidgetTheme.resolve(context)
        val today = DailyOsHelpers.todayStr()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val prog = DailyOsHelpers.calculateTodayProgress(habits, today)
        val doneSlots = prog[0]
        val totalSlots = prog[1]
        val pct = prog[2]
        val pose = RemWidgetDataHelper.resolvePrimaryPose(doneSlots, totalSlots, hour)
        val dateLabel = LocalDate.now().format(PLANNER_DATE_FMT).replaceFirstChar { it.uppercase(ID_LOCALE) }

        return RemoteViews(context.packageName, R.layout.widget_rem_planner).apply {
            setInt(R.id.planner_root, "setBackgroundResource", theme.cardBgRes)
            setTextViewText(R.id.planner_date, dateLabel)
            setTextColor(R.id.planner_date, theme.textMuted)
            setTextViewText(R.id.planner_greeting, RemWidgetDataHelper.greetingForHour(hour))
            setTextColor(R.id.planner_greeting, theme.textPrimary)
            bindOptionalRemPortrait(context, this, R.id.planner_rem_img, pose)

            setTextColor(R.id.planner_progress_label, theme.textMuted)
            setTextViewText(R.id.planner_progress_value, "$doneSlots/$totalSlots ($pct%)")
            setTextColor(R.id.planner_progress_value, theme.textPrimary)
            setProgressBar(R.id.planner_progress_bar, 100, pct.coerceIn(0, 100), false)
            // Note: progressDrawable resource cannot be swapped reliably across all OEM launchers via RemoteViews;
            // we keep the default progress drawable and emphasize 100% completion via text label & Rem pose.
            if (totalSlots > 0 && doneSlots >= totalSlots) {
                setTextViewText(R.id.planner_progress_label, "Semua habit selesai")
            } else {
                setTextViewText(R.id.planner_progress_label, "Progres habit hari ini")
            }

            val items = RemWidgetDataHelper.todayScheduledHabits(habits, today, limit = 3)
            if (items.isEmpty()) {
                setViewVisibility(R.id.planner_empty, View.VISIBLE)
                setTextColor(R.id.planner_empty, theme.textMuted)
                setViewVisibility(R.id.planner_list_container, View.GONE)
            } else {
                setViewVisibility(R.id.planner_empty, View.GONE)
                setViewVisibility(R.id.planner_list_container, View.VISIBLE)
                val rowIds = intArrayOf(R.id.planner_row_0, R.id.planner_row_1, R.id.planner_row_2)
                val chkIds = intArrayOf(R.id.planner_chk_0, R.id.planner_chk_1, R.id.planner_chk_2)
                val txtIds = intArrayOf(R.id.planner_txt_0, R.id.planner_txt_1, R.id.planner_txt_2)
                val divIds = intArrayOf(0, R.id.planner_div_1, R.id.planner_div_2)
                for (i in 0 until 3) {
                    val habit = items.getOrNull(i)
                    if (habit == null) {
                        setViewVisibility(rowIds[i], View.GONE)
                        if (divIds[i] != 0) setViewVisibility(divIds[i], View.GONE)
                        continue
                    }
                    val done = RemWidgetDataHelper.isHabitDoneToday(habit, today)
                    setViewVisibility(rowIds[i], View.VISIBLE)
                    if (divIds[i] != 0) {
                        setViewVisibility(divIds[i], View.VISIBLE)
                        setInt(divIds[i], "setBackgroundColor", theme.dividerColor)
                    }
                    setImageViewResource(chkIds[i], if (done) theme.checkOnRes else theme.checkOffRes)
                    setTextViewText(txtIds[i], habit.name)
                    setTextColor(txtIds[i], if (done) theme.textMuted else theme.textPrimary)
                    setInt(
                        txtIds[i],
                        "setPaintFlags",
                        if (done) Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG else Paint.ANTI_ALIAS_FLAG
                    )
                    setOnClickPendingIntent(
                        rowIds[i],
                        broadcastAction(
                            context,
                            requestCode = 4100 + i,
                            action = RemWidgetActionReceiver.ACTION_TOGGLE_HABIT,
                            itemId = habit.id
                        )
                    )
                }
            }

            // Action strip
            setInt(R.id.planner_btn_chat, "setBackgroundResource", theme.primaryBtnBgRes)
            setInt(R.id.planner_ico_chat, "setColorFilter", theme.primaryBtnInk)
            setTextColor(R.id.planner_lbl_chat, theme.primaryBtnInk)
            setOnClickPendingIntent(
                R.id.planner_btn_chat,
                launchActivity(context, 4120, DailyOsNotificationHelper.ACTION_OPEN_ASISTEN)
            )

            setInt(R.id.planner_btn_cuci, "setBackgroundResource", theme.btnBgRes)
            setInt(R.id.planner_ico_cuci, "setColorFilter", theme.textPrimary)
            setTextViewText(R.id.planner_lbl_cuci, "@cuci")
            setTextColor(R.id.planner_lbl_cuci, theme.textPrimary)
            setOnClickPendingIntent(
                R.id.planner_btn_cuci,
                launchActivity(context, 4121, DailyOsNotificationHelper.ACTION_PREFILL_CUCI)
            )

            setInt(R.id.planner_btn_todo, "setBackgroundResource", theme.btnBgRes)
            setInt(R.id.planner_ico_todo, "setColorFilter", theme.textPrimary)
            setTextViewText(R.id.planner_lbl_todo, "@todo")
            setTextColor(R.id.planner_lbl_todo, theme.textPrimary)
            setOnClickPendingIntent(
                R.id.planner_btn_todo,
                launchActivity(context, 4122, DailyOsNotificationHelper.ACTION_PREFILL_TODO)
            )

            setInt(R.id.planner_btn_habit, "setBackgroundResource", theme.btnBgRes)
            setInt(R.id.planner_ico_habit, "setColorFilter", theme.textPrimary)
            setTextViewText(R.id.planner_lbl_habit, "@habit")
            setTextColor(R.id.planner_lbl_habit, theme.textPrimary)
            setOnClickPendingIntent(
                R.id.planner_btn_habit,
                launchActivity(context, 4123, DailyOsNotificationHelper.ACTION_PREFILL_HABIT)
            )
        }
    }

    private fun buildClockViews(
        context: Context,
        habits: List<DailyOsHabitEntity>
    ): RemoteViews {
        val theme = RemWidgetTheme.resolve(context)
        val today = DailyOsHelpers.todayStr()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val prog = DailyOsHelpers.calculateTodayProgress(habits, today)
        val doneSlots = prog[0]
        val totalSlots = prog[1]
        val pose = RemWidgetDataHelper.resolvePrimaryPose(doneSlots, totalSlots, hour)
        val statusText = when {
            totalSlots == 0 -> "Belum ada habit"
            doneSlots >= totalSlots -> "Semua selesai"
            else -> "$doneSlots/$totalSlots habit"
        }

        return RemoteViews(context.packageName, R.layout.widget_rem_clock).apply {
            setInt(R.id.clock_hero, "setBackgroundResource", theme.clockTopBgRes)
            setInt(R.id.clock_footer, "setBackgroundResource", theme.clockBottomBgRes)
            bindOptionalRemPortrait(context, this, R.id.clock_rem_img, pose)

            setTextViewText(R.id.clock_status, statusText)
            setTextColor(R.id.clock_status, theme.textPrimary)
            setInt(R.id.clock_btn_open, "setBackgroundResource", theme.btnBgRes)
            setTextColor(R.id.clock_btn_open, theme.textPrimary)

            setOnClickPendingIntent(
                R.id.clock_hero,
                launchActivity(context, 4201, DailyOsNotificationHelper.ACTION_OPEN_ASISTEN)
            )
            setOnClickPendingIntent(
                R.id.clock_btn_open,
                launchActivity(context, 4202, DailyOsNotificationHelper.ACTION_OPEN_DAILYOS)
            )
        }
    }

    private fun buildDockViews(context: Context): RemoteViews {
        val theme = RemWidgetTheme.resolve(context)
        val ambient = AmbientPlaybackController.getInstance(context).state.value
        val title = ambient.activeLabel?.takeIf { it.isNotBlank() }
            ?: AmbientPresets.BUILT_IN.first().name
        val statusText = if (ambient.isPlaying) "Diputar" else "Dijeda"

        return RemoteViews(context.packageName, R.layout.widget_rem_dock).apply {
            setInt(R.id.dock_root, "setBackgroundResource", theme.cardBgRes)
            setInt(
                R.id.dock_btn_ambient,
                "setBackgroundResource",
                if (ambient.isPlaying) theme.circleActiveRes else theme.circleIdleRes
            )
            setImageViewResource(
                R.id.dock_btn_ambient,
                if (ambient.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            setInt(
                R.id.dock_btn_ambient,
                "setColorFilter",
                if (ambient.isPlaying) theme.primaryBtnInk else theme.textPrimary
            )
            setTextViewText(R.id.dock_track_title, title)
            setTextColor(R.id.dock_track_title, theme.textPrimary)
            setTextViewText(R.id.dock_track_state, statusText)
            setTextColor(R.id.dock_track_state, theme.textMuted)

            setInt(R.id.dock_btn_cuci, "setBackgroundResource", theme.btnBgRes)
            setTextViewText(R.id.dock_btn_cuci, "@cuci")
            setTextColor(R.id.dock_btn_cuci, theme.textPrimary)
            setInt(R.id.dock_btn_todo, "setBackgroundResource", theme.btnBgRes)
            setTextViewText(R.id.dock_btn_todo, "@todo")
            setTextColor(R.id.dock_btn_todo, theme.textPrimary)
            setInt(R.id.dock_btn_chat, "setBackgroundResource", theme.primaryBtnBgRes)
            setTextColor(R.id.dock_btn_chat, theme.primaryBtnInk)

            setOnClickPendingIntent(
                R.id.dock_btn_ambient,
                broadcastAction(context, 4301, RemWidgetActionReceiver.ACTION_AMBIENT_TOGGLE)
            )
            setOnClickPendingIntent(
                R.id.dock_ambient_meta,
                launchActivity(context, 4302, DailyOsNotificationHelper.ACTION_OPEN_ASISTEN)
            )
            setOnClickPendingIntent(
                R.id.dock_btn_cuci,
                launchActivity(context, 4303, DailyOsNotificationHelper.ACTION_PREFILL_CUCI)
            )
            setOnClickPendingIntent(
                R.id.dock_btn_todo,
                launchActivity(context, 4304, DailyOsNotificationHelper.ACTION_PREFILL_TODO)
            )
            setOnClickPendingIntent(
                R.id.dock_btn_chat,
                launchActivity(context, 4305, DailyOsNotificationHelper.ACTION_OPEN_ASISTEN)
            )
        }
    }

    private suspend fun buildBalanceViews(context: Context): RemoteViews {
        val theme = RemWidgetTheme.resolve(context)
        val db = AssistantDatabase.getInstance(context)
        val cuciDao = db.cuciMoneyDao()
        val prefs = context.getSharedPreferences("cucimoney_prefs", Context.MODE_PRIVATE)
        val visible = prefs.getBoolean("cm_vis", true)
        val savedBookId = prefs.getLong("cm_book_id", 1L)
        val books = cuciDao.getAllBooks()
        val book = books.firstOrNull { it.id == savedBookId } ?: books.firstOrNull()
        val bookName = book?.name ?: "Personal"
        val accountIds = book?.let { CuciMoneyHelpers.parseAccountIds(it.accountIdsJson).toSet() }.orEmpty()
        val accounts = cuciDao.getAllAccounts()
        val balance = if (book != null) {
            accounts.filter { it.id in accountIds }.sumOf { it.balance }
        } else 0L
        val today = CuciMoneyHelpers.todayDateStr()
        val todayExpense = if (book != null) {
            cuciDao.getTransactionsByBookAndDateRange(book.id, today, today)
                .filter { it.direction == "out" && it.transferPair == null }
                .sumOf { it.amount }
        } else 0L

        return RemoteViews(context.packageName, R.layout.widget_rem_balance).apply {
            setInt(R.id.balance_root, "setBackgroundResource", theme.cardBgRes)
            setTextColor(R.id.balance_eyebrow, theme.textMuted)
            setTextViewText(R.id.balance_book, bookName)
            setTextColor(R.id.balance_book, theme.textPrimary)

            setInt(R.id.balance_btn_eye, "setBackgroundResource", theme.btnBgRes)
            setImageViewResource(
                R.id.balance_btn_eye,
                if (visible) R.drawable.ic_widget_eye else R.drawable.ic_widget_eye_off
            )
            setInt(R.id.balance_btn_eye, "setColorFilter", theme.textPrimary)

            setTextViewText(R.id.balance_amount, CuciMoneyHelpers.formatRp(balance, visible))
            setTextColor(R.id.balance_amount, theme.textPrimary)
            setTextViewText(
                R.id.balance_today,
                if (visible) "Keluar hari ini: ${CuciMoneyHelpers.formatRp(todayExpense, true)}" else "Keluar hari ini: Disembunyikan"
            )
            setTextColor(R.id.balance_today, theme.textMuted)

            setInt(R.id.balance_btn_cuci, "setBackgroundResource", theme.primaryBtnBgRes)
            setTextViewText(R.id.balance_btn_cuci, "Catat @cuci")
            setTextColor(R.id.balance_btn_cuci, theme.primaryBtnInk)

            setOnClickPendingIntent(
                R.id.balance_btn_eye,
                broadcastAction(context, 4401, RemWidgetActionReceiver.ACTION_TOGGLE_BALANCE_VIS)
            )
            setOnClickPendingIntent(
                R.id.balance_btn_cuci,
                launchActivity(context, 4402, DailyOsNotificationHelper.ACTION_PREFILL_CUCI)
            )
            setOnClickPendingIntent(
                R.id.balance_amount,
                launchActivity(context, 4403, DailyOsNotificationHelper.ACTION_OPEN_CUCIMONEY)
            )
        }
    }

    private fun buildRhythmViews(
        context: Context,
        habits: List<DailyOsHabitEntity>,
        latestMood: String?,
        latestTitle: String?
    ): RemoteViews {
        val theme = RemWidgetTheme.resolve(context)
        val todayDate = LocalDate.now()
        val days = RemWidgetDataHelper.computeLast7Days(habits, todayDate)
        val avgPct = DailyOsHelpers.calculate7DayAvgPct(habits, todayDate.toString())

        val tileIds = intArrayOf(
            R.id.rhythm_tile_0, R.id.rhythm_tile_1, R.id.rhythm_tile_2,
            R.id.rhythm_tile_3, R.id.rhythm_tile_4, R.id.rhythm_tile_5, R.id.rhythm_tile_6
        )
        val lblIds = intArrayOf(
            R.id.rhythm_lbl_0, R.id.rhythm_lbl_1, R.id.rhythm_lbl_2,
            R.id.rhythm_lbl_3, R.id.rhythm_lbl_4, R.id.rhythm_lbl_5, R.id.rhythm_lbl_6
        )
        val scrIds = intArrayOf(
            R.id.rhythm_scr_0, R.id.rhythm_scr_1, R.id.rhythm_scr_2,
            R.id.rhythm_scr_3, R.id.rhythm_scr_4, R.id.rhythm_scr_5, R.id.rhythm_scr_6
        )
        val icoIds = intArrayOf(
            R.id.rhythm_ico_0, R.id.rhythm_ico_1, R.id.rhythm_ico_2,
            R.id.rhythm_ico_3, R.id.rhythm_ico_4, R.id.rhythm_ico_5, R.id.rhythm_ico_6
        )

        val kronikLine = when {
            !latestMood.isNullOrBlank() && !latestTitle.isNullOrBlank() -> "Kronik ($latestMood): $latestTitle"
            !latestMood.isNullOrBlank() -> "Mood terbaru Kronik: $latestMood"
            !latestTitle.isNullOrBlank() -> "Kronik terbaru: $latestTitle"
            else -> "Belum ada catatan Kronik."
        }

        return RemoteViews(context.packageName, R.layout.widget_rem_rhythm).apply {
            setInt(R.id.rhythm_root, "setBackgroundResource", theme.cardBgRes)
            setTextColor(R.id.rhythm_eyebrow, theme.textMuted)
            setTextColor(R.id.rhythm_title, theme.textPrimary)
            setInt(R.id.rhythm_avg, "setBackgroundResource", theme.pillBgRes)
            setTextViewText(R.id.rhythm_avg, "$avgPct%")
            setTextColor(R.id.rhythm_avg, theme.textPrimary)
            setInt(R.id.rhythm_divider, "setBackgroundColor", theme.dividerColor)

            for (i in 0 until 7) {
                val d = days[i]
                val (bgRes, ink, iconRes) = when (d.level) {
                    RhythmDayLevel.FULL -> Triple(theme.dayFullBgRes, theme.dayFullInk, R.drawable.ic_widget_day_full)
                    RhythmDayLevel.PARTIAL -> Triple(theme.dayPartialBgRes, theme.dayPartialInk, R.drawable.ic_widget_day_partial)
                    RhythmDayLevel.NONE -> Triple(theme.dayNoneBgRes, theme.dayNoneInk, R.drawable.ic_widget_day_none)
                }
                setInt(tileIds[i], "setBackgroundResource", bgRes)
                setTextViewText(lblIds[i], d.dayShort)
                setTextColor(lblIds[i], ink)
                setTextViewText(scrIds[i], "${d.completedHabits}/${d.scheduledHabits}")
                setTextColor(scrIds[i], ink)
                setImageViewResource(icoIds[i], iconRes)
                setInt(icoIds[i], "setColorFilter", ink)
            }

            setTextViewText(R.id.rhythm_kronik, kronikLine)
            setTextColor(R.id.rhythm_kronik, theme.textMuted)
            setInt(R.id.rhythm_btn_kronik, "setBackgroundResource", theme.btnBgRes)
            setTextColor(R.id.rhythm_btn_kronik, theme.textPrimary)
            setOnClickPendingIntent(
                R.id.rhythm_btn_kronik,
                launchActivity(context, 4501, DailyOsNotificationHelper.ACTION_OPEN_KRONIK)
            )
            setOnClickPendingIntent(
                R.id.rhythm_root,
                launchActivity(context, 4502, DailyOsNotificationHelper.ACTION_OPEN_DAILYOS)
            )
        }
    }

    private fun buildFocusViews(
        context: Context,
        todos: List<com.ecosystemku.assistant.data.local.DailyOsTodoEntity>
    ): RemoteViews {
        val theme = RemWidgetTheme.resolve(context)
        val pendingCount = todos.count { !it.done }
        val items = RemWidgetDataHelper.pendingTodosForWidget(todos, limit = 3)
        val ambient = AmbientPlaybackController.getInstance(context).state.value
        val trackTitle = ambient.activeLabel?.takeIf { it.isNotBlank() }
            ?: AmbientPresets.BUILT_IN.first().name
        val trackStatus = if (ambient.isPlaying) "Suara Fokus · Diputar" else "Suara Fokus · Dijeda"

        return RemoteViews(context.packageName, R.layout.widget_rem_focus).apply {
            setInt(R.id.focus_root, "setBackgroundResource", theme.cardBgRes)
            setTextColor(R.id.focus_eyebrow, theme.textMuted)
            setTextViewText(
                R.id.focus_title,
                if (pendingCount == 0) "Semua tugas selesai" else "$pendingCount tugas belum selesai"
            )
            setTextColor(R.id.focus_title, theme.textPrimary)
            setInt(R.id.focus_btn_open, "setBackgroundResource", theme.btnBgRes)
            setTextColor(R.id.focus_btn_open, theme.textPrimary)
            setOnClickPendingIntent(
                R.id.focus_btn_open,
                launchActivity(context, 4601, DailyOsNotificationHelper.ACTION_OPEN_DAILYOS)
            )

            if (items.isEmpty()) {
                setViewVisibility(R.id.focus_empty, View.VISIBLE)
                setTextColor(R.id.focus_empty, theme.textMuted)
                setViewVisibility(R.id.focus_list_container, View.GONE)
            } else {
                setViewVisibility(R.id.focus_empty, View.GONE)
                setViewVisibility(R.id.focus_list_container, View.VISIBLE)
                val rowIds = intArrayOf(R.id.focus_row_0, R.id.focus_row_1, R.id.focus_row_2)
                val chkIds = intArrayOf(R.id.focus_chk_0, R.id.focus_chk_1, R.id.focus_chk_2)
                val txtIds = intArrayOf(R.id.focus_txt_0, R.id.focus_txt_1, R.id.focus_txt_2)
                val priIds = intArrayOf(R.id.focus_pri_0, R.id.focus_pri_1, R.id.focus_pri_2)
                val divIds = intArrayOf(0, R.id.focus_div_1, R.id.focus_div_2)
                for (i in 0 until 3) {
                    val todo = items.getOrNull(i)
                    if (todo == null) {
                        setViewVisibility(rowIds[i], View.GONE)
                        if (divIds[i] != 0) setViewVisibility(divIds[i], View.GONE)
                        continue
                    }
                    setViewVisibility(rowIds[i], View.VISIBLE)
                    if (divIds[i] != 0) {
                        setViewVisibility(divIds[i], View.VISIBLE)
                        setInt(divIds[i], "setBackgroundColor", theme.dividerColor)
                    }
                    setImageViewResource(chkIds[i], theme.checkOffRes)
                    setTextViewText(txtIds[i], todo.title)
                    setTextColor(txtIds[i], theme.textPrimary)
                    setInt(priIds[i], "setBackgroundResource", theme.pillBgRes)
                    setTextViewText(priIds[i], RemWidgetDataHelper.priorityLabelId(todo.priority))
                    setTextColor(priIds[i], theme.accentText)
                    setOnClickPendingIntent(
                        rowIds[i],
                        broadcastAction(
                            context,
                            requestCode = 4610 + i,
                            action = RemWidgetActionReceiver.ACTION_TOGGLE_TODO,
                            itemId = todo.id
                        )
                    )
                }
            }

            setInt(R.id.focus_divider, "setBackgroundColor", theme.dividerColor)
            bindOptionalRemPortrait(context, this, R.id.focus_rem_img, RemWidgetPose.FOCUS)

            setTextViewText(R.id.focus_track_title, trackTitle)
            setTextColor(R.id.focus_track_title, theme.textPrimary)
            setTextViewText(R.id.focus_track_state, trackStatus)
            setTextColor(R.id.focus_track_state, theme.textMuted)

            setInt(R.id.focus_btn_prev, "setBackgroundResource", theme.btnBgRes)
            setInt(R.id.focus_btn_prev, "setColorFilter", theme.textPrimary)
            setInt(
                R.id.focus_btn_play,
                "setBackgroundResource",
                if (ambient.isPlaying) theme.circleActiveRes else theme.circleIdleRes
            )
            setImageViewResource(
                R.id.focus_btn_play,
                if (ambient.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            setInt(
                R.id.focus_btn_play,
                "setColorFilter",
                if (ambient.isPlaying) theme.primaryBtnInk else theme.textPrimary
            )
            setInt(R.id.focus_btn_next, "setBackgroundResource", theme.btnBgRes)
            setInt(R.id.focus_btn_next, "setColorFilter", theme.textPrimary)

            setOnClickPendingIntent(
                R.id.focus_btn_prev,
                broadcastAction(context, 4620, RemWidgetActionReceiver.ACTION_AMBIENT_PREV)
            )
            setOnClickPendingIntent(
                R.id.focus_btn_play,
                broadcastAction(context, 4621, RemWidgetActionReceiver.ACTION_AMBIENT_TOGGLE)
            )
            setOnClickPendingIntent(
                R.id.focus_btn_next,
                broadcastAction(context, 4622, RemWidgetActionReceiver.ACTION_AMBIENT_NEXT)
            )
        }
    }

    private fun bindOptionalRemPortrait(
        context: Context,
        views: RemoteViews,
        imageViewId: Int,
        pose: RemWidgetPose
    ) {
        val resId = context.resources.getIdentifier(pose.drawableName, "drawable", context.packageName)
        if (resId != 0) {
            views.setImageViewResource(imageViewId, resId)
            views.setViewVisibility(imageViewId, View.VISIBLE)
        } else {
            views.setViewVisibility(imageViewId, View.GONE)
        }
    }

    private fun resolveIds(
        context: Context,
        providerClass: Class<*>,
        specificIds: IntArray?
    ): IntArray {
        val manager = AppWidgetManager.getInstance(context)
        return specificIds?.takeIf { it.isNotEmpty() }
            ?: manager.getAppWidgetIds(ComponentName(context, providerClass))
    }

    private fun pushViews(context: Context, ids: IntArray, views: RemoteViews) {
        val manager = AppWidgetManager.getInstance(context)
        ids.forEach { id -> manager.updateAppWidget(id, views) }
    }

    private fun launchActivity(
        context: Context,
        requestCode: Int,
        launchAction: String
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(DailyOsNotificationHelper.EXTRA_LAUNCH_ACTION, launchAction)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun broadcastAction(
        context: Context,
        requestCode: Int,
        action: String,
        itemId: String? = null
    ): PendingIntent {
        val intent = Intent(context, RemWidgetActionReceiver::class.java).apply {
            this.action = action
            if (itemId != null) {
                putExtra(RemWidgetActionReceiver.EXTRA_ITEM_ID, itemId)
            }
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
