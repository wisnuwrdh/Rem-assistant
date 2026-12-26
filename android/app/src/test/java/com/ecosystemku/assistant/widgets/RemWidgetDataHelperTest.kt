package com.ecosystemku.assistant.widgets

import com.ecosystemku.assistant.data.audio.AmbientMixPreset
import com.ecosystemku.assistant.data.local.DailyOsHabitEntity
import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemWidgetDataHelperTest {

    @Test
    fun resolvePrimaryPosePrioritizesDoneThenSleepyThenCalm() {
        assertEquals(RemWidgetPose.DONE, RemWidgetDataHelper.resolvePrimaryPose(3, 3, 14))
        assertEquals(RemWidgetPose.DONE, RemWidgetDataHelper.resolvePrimaryPose(3, 3, 23))
        assertEquals(RemWidgetPose.SLEEPY, RemWidgetDataHelper.resolvePrimaryPose(1, 3, 22))
        assertEquals(RemWidgetPose.SLEEPY, RemWidgetDataHelper.resolvePrimaryPose(0, 0, 3))
        assertEquals(RemWidgetPose.CALM, RemWidgetDataHelper.resolvePrimaryPose(2, 3, 12))
        assertEquals(RemWidgetPose.CALM, RemWidgetDataHelper.resolvePrimaryPose(0, 0, 9))
    }

    @Test
    fun greetingForHourFollowsIndonesianDayPeriods() {
        assertEquals("Selamat pagi", RemWidgetDataHelper.greetingForHour(7))
        assertEquals("Selamat siang", RemWidgetDataHelper.greetingForHour(12))
        assertEquals("Selamat sore", RemWidgetDataHelper.greetingForHour(16))
        assertEquals("Selamat malam", RemWidgetDataHelper.greetingForHour(21))
        assertEquals("Selamat malam", RemWidgetDataHelper.greetingForHour(2))
    }

    @Test
    fun nextHabitSubIdToToggleSelectsIncompleteSubtaskOrLastWhenComplete() {
        val single = DailyOsHabitEntity(id = "h1", name = "Minum air")
        assertEquals("main", RemWidgetDataHelper.nextHabitSubIdToToggle(single, "2026-12-26"))

        val multi = DailyOsHabitEntity(
            id = "h2",
            name = "Olahraga",
            subTasksJson = """[{"id":"s1","text":"Pemanasan"},{"id":"s2","text":"Lari"}]""",
            historyJson = """{"2026-12-26":[{"id":"s1","text":"Pemanasan","completedAt":""}]}"""
        )
        assertFalse(RemWidgetDataHelper.isHabitDoneToday(multi, "2026-12-26"))
        assertEquals("s2", RemWidgetDataHelper.nextHabitSubIdToToggle(multi, "2026-12-26"))

        val multiDone = multi.copy(
            historyJson = """{"2026-12-26":[{"id":"s1","text":"Pemanasan","completedAt":""},{"id":"s2","text":"Lari","completedAt":""}]}"""
        )
        assertTrue(RemWidgetDataHelper.isHabitDoneToday(multiDone, "2026-12-26"))
        assertEquals("s2", RemWidgetDataHelper.nextHabitSubIdToToggle(multiDone, "2026-12-26"))
    }

    @Test
    fun computeLast7DaysMarksFullPartialAndNoneLevels() {
        val today = LocalDate.of(2026, 12, 26)
        val dayFull = today.minusDays(1).toString()
        val dayPartial = today.toString()
        val habits = listOf(
            DailyOsHabitEntity(
                id = "h1",
                name = "Baca",
                historyJson = """{"$dayFull":[{"id":"main","text":"Baca","completedAt":""}],"$dayPartial":[{"id":"main","text":"Baca","completedAt":""}]}"""
            ),
            DailyOsHabitEntity(
                id = "h2",
                name = "Jalan",
                historyJson = """{"$dayFull":[{"id":"main","text":"Jalan","completedAt":""}]}"""
            )
        )
        val days = RemWidgetDataHelper.computeLast7Days(habits, today)
        assertEquals(7, days.size)
        assertEquals(RhythmDayLevel.NONE, days[4].level)
        assertEquals(RhythmDayLevel.FULL, days[5].level)
        assertEquals(2, days[5].completedHabits)
        assertEquals(RhythmDayLevel.PARTIAL, days[6].level)
        assertEquals(1, days[6].completedHabits)
        assertTrue(days[6].isToday)
    }

    @Test
    fun pendingTodosSortByPriorityThenDeadlineAndLimit() {
        val todos = listOf(
            DailyOsTodoEntity(id = "d", title = "Done", priority = "urgent", done = true),
            DailyOsTodoEntity(id = "n", title = "Normal", priority = "normal", sortOrder = 0),
            DailyOsTodoEntity(id = "u2", title = "Urgent late", priority = "urgent", deadline = "2026-12-30"),
            DailyOsTodoEntity(id = "u1", title = "Urgent early", priority = "urgent", deadline = "2026-12-27"),
            DailyOsTodoEntity(id = "s", title = "Soon", priority = "soon", sortOrder = 0)
        )
        val picked = RemWidgetDataHelper.pendingTodosForWidget(todos, limit = 3)
        assertEquals(listOf("u1", "u2", "s"), picked.map { it.id })
        assertEquals("Tinggi", RemWidgetDataHelper.priorityLabelId("urgent"))
        assertEquals("Sedang", RemWidgetDataHelper.priorityLabelId("soon"))
        assertEquals("Ringan", RemWidgetDataHelper.priorityLabelId("normal"))
    }

    @Test
    fun resolveCyclePresetWrapsAroundForwardAndBackward() {
        val presets = listOf(
            AmbientMixPreset("p1", "Hujan Malam", mapOf("rain" to 0.5f), true),
            AmbientMixPreset("p2", "Fokus Kafe", mapOf("coffee_shop" to 0.5f), true),
            AmbientMixPreset("p3", "Malam Salju", mapOf("snow_wind" to 0.5f), true)
        )
        assertNull(RemWidgetDataHelper.resolveCyclePreset(emptyList(), null, 1))
        assertEquals("Hujan Malam", RemWidgetDataHelper.resolveCyclePreset(presets, null, 1)?.name)
        assertEquals("Malam Salju", RemWidgetDataHelper.resolveCyclePreset(presets, null, -1)?.name)
        assertEquals("Hujan Malam", RemWidgetDataHelper.resolveCyclePreset(presets, "Malam Salju", 1)?.name)
        assertEquals("Malam Salju", RemWidgetDataHelper.resolveCyclePreset(presets, "Hujan Malam", -1)?.name)
    }
}
