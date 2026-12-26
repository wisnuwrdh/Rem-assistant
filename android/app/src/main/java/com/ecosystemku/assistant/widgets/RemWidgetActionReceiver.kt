package com.ecosystemku.assistant.widgets

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ecosystemku.assistant.data.audio.AmbientPlaybackController
import com.ecosystemku.assistant.data.audio.AmbientPresets
import com.ecosystemku.assistant.data.local.AssistantDatabase
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHistoryLog
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles interactive clicks directly from Home Screen widgets (habit/todo check-offs,
 * CuciMoney+ balance visibility toggle, and Ambient playback controls).
 */
class RemWidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext

        when (action) {
            ACTION_AMBIENT_TOGGLE -> {
                val controller = AmbientPlaybackController.getInstance(appContext)
                val current = controller.state.value
                if (!current.isPlaying && !current.hasActiveVolume) {
                    val preset = current.customMixes.firstOrNull() ?: AmbientPresets.BUILT_IN.first()
                    controller.applyPreset(preset)
                } else {
                    controller.togglePlaying()
                }
                RemWidgetUpdater.refreshAmbient(appContext)
                return
            }
            ACTION_AMBIENT_NEXT, ACTION_AMBIENT_PREV -> {
                val controller = AmbientPlaybackController.getInstance(appContext)
                val current = controller.state.value
                val allPresets = AmbientPresets.BUILT_IN + current.customMixes
                val delta = if (action == ACTION_AMBIENT_NEXT) 1 else -1
                val target = RemWidgetDataHelper.resolveCyclePreset(allPresets, current.activeLabel, delta)
                if (target != null) {
                    controller.applyPreset(target)
                }
                RemWidgetUpdater.refreshAmbient(appContext)
                return
            }
            ACTION_TOGGLE_BALANCE_VIS -> {
                val prefs = appContext.getSharedPreferences("cucimoney_prefs", Context.MODE_PRIVATE)
                val current = prefs.getBoolean("cm_vis", true)
                prefs.edit().putBoolean("cm_vis", !current).apply()
                RemWidgetUpdater.refreshBalance(appContext)
                return
            }
        }

        val pendingResult = goAsync()
        scope.launch {
            try {
                val db = AssistantDatabase.getInstance(appContext)
                when (action) {
                    ACTION_TOGGLE_HABIT -> {
                        val habitId = intent.getStringExtra(EXTRA_ITEM_ID)?.takeIf { it.isNotBlank() } ?: return@launch
                        val dao = db.dailyOsDao()
                        val habit = dao.getHabitById(habitId) ?: return@launch
                        val today = DailyOsHelpers.todayStr()
                        if (!DailyOsHelpers.isHabitScheduled(habit, today)) return@launch
                        val subId = RemWidgetDataHelper.nextHabitSubIdToToggle(habit, today)
                        val subs = DailyOsHelpers.parseSubTasks(habit.subTasksJson)
                        val labelText = if (subId == "main") {
                            habit.name
                        } else {
                            subs.firstOrNull { it.id == subId }?.text ?: subId
                        }
                        val hist = DailyOsHelpers.parseHistory(habit.historyJson).toMutableMap()
                        val todayLogs = hist[today].orEmpty().toMutableList()
                        val existingIdx = todayLogs.indexOfFirst { it.id == subId }
                        if (existingIdx >= 0) {
                            todayLogs.removeAt(existingIdx)
                        } else {
                            todayLogs.add(
                                DailyOsHistoryLog(
                                    id = subId,
                                    text = labelText,
                                    completedAt = Instant.now().toString()
                                )
                            )
                        }
                        hist[today] = todayLogs
                        dao.upsertHabit(habit.copy(historyJson = DailyOsHelpers.encodeHistory(hist)))
                        RemWidgetUpdater.refreshDailyOs(appContext)
                    }
                    ACTION_TOGGLE_TODO -> {
                        val todoId = intent.getStringExtra(EXTRA_ITEM_ID)?.takeIf { it.isNotBlank() } ?: return@launch
                        val dao = db.dailyOsDao()
                        val todo = dao.getTodoById(todoId) ?: return@launch
                        val nextDone = !todo.done
                        dao.upsertTodo(
                            todo.copy(
                                done = nextDone,
                                completedAt = if (nextDone) Instant.now().toString() else null
                            )
                        )
                        RemWidgetUpdater.refreshFocus(appContext)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_HABIT = "com.ecosystemku.assistant.widget.TOGGLE_HABIT"
        const val ACTION_TOGGLE_TODO = "com.ecosystemku.assistant.widget.TOGGLE_TODO"
        const val ACTION_TOGGLE_BALANCE_VIS = "com.ecosystemku.assistant.widget.TOGGLE_BALANCE_VIS"
        const val ACTION_AMBIENT_TOGGLE = "com.ecosystemku.assistant.widget.AMBIENT_TOGGLE"
        const val ACTION_AMBIENT_NEXT = "com.ecosystemku.assistant.widget.AMBIENT_NEXT"
        const val ACTION_AMBIENT_PREV = "com.ecosystemku.assistant.widget.AMBIENT_PREV"
        const val EXTRA_ITEM_ID = "widget_item_id"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
