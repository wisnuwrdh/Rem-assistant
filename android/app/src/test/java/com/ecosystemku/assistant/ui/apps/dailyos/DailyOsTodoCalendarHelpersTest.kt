package com.ecosystemku.assistant.ui.apps.dailyos

import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyOsTodoCalendarHelpersTest {

    private val sampleTodos = listOf(
        DailyOsTodoEntity(id = "t1", title = "Selesai normal", priority = "normal", deadline = "2026-12-14", done = true, sortOrder = 0),
        DailyOsTodoEntity(id = "t2", title = "Minggu ini", priority = "soon", deadline = " 2026-12-14 ", done = false, sortOrder = 1),
        DailyOsTodoEntity(id = "t3", title = "Mendesak", priority = "urgent", deadline = "2026-12-14", done = false, sortOrder = 2),
        DailyOsTodoEntity(id = "t4", title = "Selesai urgent", priority = "urgent", deadline = "2026-12-14", done = true, sortOrder = 3),
        DailyOsTodoEntity(id = "t5", title = "Hari lain", priority = "urgent", deadline = "2026-12-15", done = false, sortOrder = 4),
        DailyOsTodoEntity(id = "t6", title = "Tanpa tanggal normal", priority = "normal", deadline = "", done = false, sortOrder = 5),
        DailyOsTodoEntity(id = "t7", title = "Tanpa tanggal urgent", priority = "urgent", deadline = "   ", done = false, sortOrder = 6),
        DailyOsTodoEntity(id = "t8", title = "Tanpa tanggal selesai", priority = "urgent", deadline = "", done = true, sortOrder = 7)
    )

    @Test
    fun todosForDateMatchesTrimmedDateAndSortsPendingAndPriorityFirst() {
        val result = DailyOsHelpers.todosForDate(sampleTodos, "2026-12-14")
        assertEquals(listOf("t3", "t2", "t4", "t1"), result.map { it.id })
    }

    @Test
    fun todosForDateReturnsEmptyForBlankDate() {
        assertEquals(emptyList<DailyOsTodoEntity>(), DailyOsHelpers.todosForDate(sampleTodos, ""))
        assertEquals(emptyList<DailyOsTodoEntity>(), DailyOsHelpers.todosForDate(sampleTodos, "   "))
    }

    @Test
    fun unscheduledActiveTodosExcludesDatedAndDoneTodos() {
        val result = DailyOsHelpers.unscheduledActiveTodos(sampleTodos)
        assertEquals(listOf("t7", "t6"), result.map { it.id })
    }

    @Test
    fun todoCalendarDotsPrioritizesPendingAndRespectsMaxDots() {
        val dots = DailyOsHelpers.todoCalendarDots(sampleTodos, "2026-12-14", maxDots = 3)
        assertEquals(
            listOf(
                DailyOsTodoDot(priority = "urgent", done = false),
                DailyOsTodoDot(priority = "soon", done = false),
                DailyOsTodoDot(priority = "urgent", done = true)
            ),
            dots
        )
    }

    @Test
    fun todoCalendarDotsReturnsEmptyWhenNoTodosOnDate() {
        assertEquals(emptyList<DailyOsTodoDot>(), DailyOsHelpers.todoCalendarDots(sampleTodos, "2026-12-20"))
    }
}
