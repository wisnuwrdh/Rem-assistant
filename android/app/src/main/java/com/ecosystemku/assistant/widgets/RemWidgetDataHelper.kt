package com.ecosystemku.assistant.widgets

import com.ecosystemku.assistant.data.audio.AmbientMixPreset
import com.ecosystemku.assistant.data.local.DailyOsHabitEntity
import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import java.time.LocalDate

enum class RemWidgetPose(val drawableName: String) {
    CALM("widget_rem_calm"),
    DONE("widget_rem_done"),
    SLEEPY("widget_rem_sleepy"),
    FOCUS("widget_rem_focus")
}

enum class RhythmDayLevel {
    FULL,
    PARTIAL,
    NONE
}

data class RhythmDaySummary(
    val date: LocalDate,
    val dayShort: String,
    val completedHabits: Int,
    val scheduledHabits: Int,
    val level: RhythmDayLevel,
    val isToday: Boolean
)

/**
 * Pure JVM helper for widget state calculation so core logic stays unit-testable
 * without Android framework dependencies.
 */
object RemWidgetDataHelper {

    fun greetingForHour(hourOfDay: Int): String = when (hourOfDay) {
        in 4..10 -> "Selamat pagi"
        in 11..14 -> "Selamat siang"
        in 15..17 -> "Selamat sore"
        else -> "Selamat malam"
    }

    fun resolvePrimaryPose(
        doneSlots: Int,
        totalSlots: Int,
        hourOfDay: Int
    ): RemWidgetPose {
        if (totalSlots > 0 && doneSlots >= totalSlots) return RemWidgetPose.DONE
        if (hourOfDay >= 22 || hourOfDay < 5) return RemWidgetPose.SLEEPY
        return RemWidgetPose.CALM
    }

    fun todayScheduledHabits(
        habits: List<DailyOsHabitEntity>,
        today: String,
        limit: Int = 3
    ): List<DailyOsHabitEntity> {
        if (limit <= 0) return emptyList()
        return habits
            .asSequence()
            .filter { !it.archived && DailyOsHelpers.isHabitScheduled(it, today) }
            .sortedBy { it.sortOrder }
            .take(limit)
            .toList()
    }

    fun isHabitDoneToday(habit: DailyOsHabitEntity, today: String): Boolean {
        val subs = DailyOsHelpers.parseSubTasks(habit.subTasksJson)
        val total = if (subs.isNotEmpty()) subs.size else 1
        val done = DailyOsHelpers.parseHistory(habit.historyJson)[today].orEmpty().size
        return done >= total
    }

    /**
     * Picks the sub-task ID to toggle from a single widget tap:
     * - For single-check habits (no sub-tasks), returns `"main"`.
     * - For multi-step habits, checks the first incomplete sub-task, or unchecks the last
     *   completed sub-task when all are already complete.
     */
    fun nextHabitSubIdToToggle(habit: DailyOsHabitEntity, today: String): String {
        val subs = DailyOsHelpers.parseSubTasks(habit.subTasksJson)
        if (subs.isEmpty()) return "main"
        val doneIds = DailyOsHelpers.parseHistory(habit.historyJson)[today].orEmpty().map { it.id }.toSet()
        return subs.firstOrNull { it.id !in doneIds }?.id ?: subs.last().id
    }

    fun priorityLabelId(priority: String): String = when (priority) {
        "urgent" -> "Tinggi"
        "soon" -> "Sedang"
        else -> "Ringan"
    }

    private fun todoPriorityRank(priority: String): Int = when (priority) {
        "urgent" -> 0
        "soon" -> 1
        else -> 2
    }

    fun pendingTodosForWidget(
        todos: List<DailyOsTodoEntity>,
        limit: Int = 3
    ): List<DailyOsTodoEntity> {
        if (limit <= 0) return emptyList()
        return todos
            .asSequence()
            .filter { !it.done }
            .sortedWith(compareBy({ todoPriorityRank(it.priority) }, { it.deadline.ifBlank { "9999-12-31" } }, { it.sortOrder }))
            .take(limit)
            .toList()
    }

    fun computeLast7Days(
        habits: List<DailyOsHabitEntity>,
        today: LocalDate
    ): List<RhythmDaySummary> {
        val activeHabits = habits.filter { !it.archived }
        return (6 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val dateStr = date.toString()
            var scheduled = 0
            var completed = 0
            for (h in activeHabits) {
                if (!DailyOsHelpers.isHabitScheduled(h, date)) continue
                scheduled++
                if (isHabitDoneToday(h, dateStr)) completed++
            }
            val level = when {
                scheduled > 0 && completed >= scheduled -> RhythmDayLevel.FULL
                completed > 0 -> RhythmDayLevel.PARTIAL
                else -> RhythmDayLevel.NONE
            }
            RhythmDaySummary(
                date = date,
                dayShort = DailyOsHelpers.dayShortLabel(DailyOsHelpers.dayOfWeekNum(date)),
                completedHabits = completed,
                scheduledHabits = scheduled,
                level = level,
                isToday = offset == 0
            )
        }
    }

    fun resolveCyclePreset(
        presets: List<AmbientMixPreset>,
        currentLabel: String?,
        delta: Int
    ): AmbientMixPreset? {
        if (presets.isEmpty()) return null
        val curIdx = if (currentLabel.isNullOrBlank()) {
            -1
        } else {
            presets.indexOfFirst { it.name.equals(currentLabel.trim(), ignoreCase = true) }
        }
        val nextIdx = if (curIdx < 0) {
            if (delta >= 0) 0 else presets.lastIndex
        } else {
            Math.floorMod(curIdx + delta, presets.size)
        }
        return presets[nextIdx]
    }
}
