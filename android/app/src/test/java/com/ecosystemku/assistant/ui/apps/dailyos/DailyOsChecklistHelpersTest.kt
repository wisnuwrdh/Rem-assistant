package com.ecosystemku.assistant.ui.apps.dailyos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyOsChecklistHelpersTest {

    private val habitSubs = listOf(
        DailyOsSubTask(id = "s1", text = "Minum air"),
        DailyOsSubTask(id = "s2", text = "Jalan kaki 30 menit")
    )

    private val todoSubs = listOf(
        DailyOsTodoSubtask(id = "t1", text = "Siapkan dokumen", done = true),
        DailyOsTodoSubtask(id = "t2", text = "Kirim email", done = false)
    )

    @Test
    fun findHabitSubTaskMatchesIdExactTextThenPartialText() {
        assertEquals("s2", DailyOsHelpers.findHabitSubTask(habitSubs, "S2")?.id)
        assertEquals("s1", DailyOsHelpers.findHabitSubTask(habitSubs, "minum air")?.id)
        assertEquals("s2", DailyOsHelpers.findHabitSubTask(habitSubs, "jalan kaki")?.id)
    }

    @Test
    fun findHabitSubTaskReturnsNullForBlankOrUnknownItem() {
        assertNull(DailyOsHelpers.findHabitSubTask(habitSubs, ""))
        assertNull(DailyOsHelpers.findHabitSubTask(habitSubs, "   "))
        assertNull(DailyOsHelpers.findHabitSubTask(habitSubs, "meditasi"))
    }

    @Test
    fun findTodoSubtaskMatchesIdAndText() {
        assertEquals("t2", DailyOsHelpers.findTodoSubtask(todoSubs, "t2")?.id)
        assertEquals("t1", DailyOsHelpers.findTodoSubtask(todoSubs, "dokumen")?.id)
        assertNull(DailyOsHelpers.findTodoSubtask(todoSubs, "tidak ada"))
    }

    @Test
    fun formatHabitChecklistMarksDoneItemsFromTodayLogs() {
        val logs = listOf(DailyOsHistoryLog(id = "s1", text = "Minum air"))
        assertEquals(
            "[s1] Minum air ✓; [s2] Jalan kaki 30 menit ✗",
            DailyOsHelpers.formatHabitChecklist(habitSubs, logs)
        )
    }

    @Test
    fun formatChecklistIsEmptyWhenNoSubtasks() {
        assertEquals("", DailyOsHelpers.formatHabitChecklist(emptyList(), emptyList()))
        assertEquals("", DailyOsHelpers.formatTodoChecklist(emptyList()))
    }

    @Test
    fun formatTodoChecklistReflectsDoneFlag() {
        assertEquals(
            "[t1] Siapkan dokumen ✓; [t2] Kirim email ✗",
            DailyOsHelpers.formatTodoChecklist(todoSubs)
        )
    }

    @Test
    fun habitTodayStatusDistinguishesFullPartialAndNone() {
        val logs1 = listOf(DailyOsHistoryLog(id = "s1"))
        val logsAll = listOf(DailyOsHistoryLog(id = "s1"), DailyOsHistoryLog(id = "s2"))

        assertEquals("selesai penuh hari ini", DailyOsHelpers.habitTodayStatus(habitSubs, logsAll, true))
        assertEquals("sebagian hari ini (1/2)", DailyOsHelpers.habitTodayStatus(habitSubs, logs1, true))
        assertEquals("belum hari ini", DailyOsHelpers.habitTodayStatus(habitSubs, emptyList(), true))
        assertEquals("tidak terjadwal hari ini", DailyOsHelpers.habitTodayStatus(habitSubs, emptyList(), false))
    }

    @Test
    fun habitTodayStatusTreatsHabitWithoutSubtasksAsSingleItem() {
        val main = listOf(DailyOsHistoryLog(id = "main"))
        assertEquals("selesai penuh hari ini", DailyOsHelpers.habitTodayStatus(emptyList(), main, true))
        assertEquals("belum hari ini", DailyOsHelpers.habitTodayStatus(emptyList(), emptyList(), true))
    }
}
