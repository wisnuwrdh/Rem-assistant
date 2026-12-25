package com.ecosystemku.assistant.ui.apps.dailyos

import com.ecosystemku.assistant.data.local.DailyOsHabitEntity
import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class DailyOsStatsOptimizationTest {

    @Test
    fun isHabitScheduled_setOverloadMatchesStringOverloadAcrossAllWeekdays() {
        val monWedFri = setOf(1, 3, 5)
        val habit = DailyOsHabitEntity(id = "h1", name = "Lari", activeDaysJson = "[1,3,5]")
        for (day in 0..6) {
            val date = LocalDate.of(2026, 12, 20).plusDays(day.toLong()) // 2026-12-20 is Sunday (0)
            val expected = DailyOsHelpers.isHabitScheduled(habit, date.toString())
            assertEquals(expected, DailyOsHelpers.isHabitScheduled(monWedFri, DailyOsHelpers.dayOfWeekNum(date)))
            assertEquals(expected, DailyOsHelpers.isHabitScheduled(habit, date))
        }
        assertTrue(DailyOsHelpers.isHabitScheduled(emptySet(), 0))
    }

    @Test
    fun calculateOverallStreak_skipsUnscheduledDaysAndExitsEarlyWhenNoLogs() {
        val emptyHabit = DailyOsHabitEntity(id = "h0", name = "Kosong")
        assertEquals(0, DailyOsHelpers.calculateOverallStreak(emptyList(), "2026-12-22"))
        assertEquals(0, DailyOsHelpers.calculateOverallStreak(listOf(emptyHabit), "2026-12-22"))
        val weekdayHabit = DailyOsHabitEntity(
            id = "h1",
            name = "Kerja",
            activeDaysJson = "[1,2,3,4,5]",
            historyJson = """{"2026-12-18":[{"id":"main"}],"2026-12-21":[{"id":"main"}]}"""
        )
        assertEquals(2, DailyOsHelpers.calculateOverallStreak(listOf(weekdayHabit), "2026-12-22"))
    }

    @Test
    fun calculateHabitStreak_andOverallStreak_handleFutureOnlyAndMalformedHistoryKeys() {
        val futureOnly = DailyOsHabitEntity(
            id = "hf",
            name = "Masa Depan",
            historyJson = """{"2026-12-25":[{"id":"main"}]}"""
        )
        assertEquals(0, DailyOsHelpers.calculateHabitStreak(futureOnly, "2026-12-22"))
        assertEquals(0, DailyOsHelpers.calculateOverallStreak(listOf(futureOnly), "2026-12-22"))

        val malformedOnly = DailyOsHabitEntity(
            id = "hm0",
            name = "Key Rusak",
            historyJson = """{"not-a-date":[{"id":"main"}],"2026-13-45":[{"id":"main"}],"2026-12-22 extra":[{"id":"main"}]}"""
        )
        assertEquals(0, DailyOsHelpers.calculateHabitStreak(malformedOnly, "2026-12-22"))
        assertEquals(0, DailyOsHelpers.calculateOverallStreak(listOf(malformedOnly), "2026-12-22"))

        val mixedKeys = DailyOsHabitEntity(
            id = "hm1",
            name = "Campur",
            historyJson = """{"not-a-date":[{"id":"main"}],"2026-13-45":[{"id":"main"}],"2026-12-22 extra":[{"id":"main"}],"2026-12-21":[{"id":"main"}]}"""
        )
        assertEquals(1, DailyOsHelpers.calculateHabitStreak(mixedKeys, "2026-12-22"))
        assertEquals(1, DailyOsHelpers.calculateOverallStreak(listOf(mixedKeys), "2026-12-22"))
    }

    @Test
    fun calculateHabitStreak_and30DayStats_preserveRatesAndWeakDays() {
        assertTrue(DailyOsHelpers.getHabitStats30Days(emptyList(), "2026-12-22").isEmpty())
        val friSkipHabit = DailyOsHabitEntity(
            id = "h2",
            name = "Gym",
            activeDaysJson = "[1,3,5]",
            historyJson = """{"2026-12-21":[{"id":"main"}],"2026-12-16":[{"id":"main"}],"2026-12-14":[{"id":"main"}]}"""
        )
        val stats = DailyOsHelpers.getHabitStats30Days(listOf(friSkipHabit), "2026-12-22")
        assertEquals(1, stats.size)
        assertTrue("Jumat" in stats[0].weakDays)
        assertEquals(DailyOsHelpers.calculateHabitStreak(friSkipHabit, "2026-12-22"), stats[0].currentStreak)
    }

    @Test
    fun calculate7DayAvgPct_computesExactPercentageForScheduledSubtasks() {
        assertEquals(0, DailyOsHelpers.calculate7DayAvgPct(emptyList(), "2026-12-22"))
        // 2026-12-16 (Wed) .. 2026-12-22 (Tue) has 5 Mon-Fri days * 2 subtasks = 10 slots; 5 done = 50%
        val weekdayHabit = DailyOsHabitEntity(
            id = "h7",
            name = "Belajar",
            activeDaysJson = "[1,2,3,4,5]",
            subTasksJson = """[{"id":"s1","text":"A"},{"id":"s2","text":"B"}]""",
            historyJson = """{"2026-12-22":[{"id":"s1"},{"id":"s2"}],"2026-12-21":[{"id":"s1"}],"2026-12-18":[{"id":"s1"},{"id":"s2"}]}"""
        )
        assertEquals(50, DailyOsHelpers.calculate7DayAvgPct(listOf(weekdayHabit), "2026-12-22"))
    }

    @Test
    fun formatMonthYear_andTrendPoints_andSummaryMarkdown_produceExpectedFormattedOutput() {
        assertEquals("Desember 2026", DailyOsHelpers.formatMonthYear(YearMonth.of(2026, 12)))
        val h = DailyOsHabitEntity(
            id = "h3",
            name = "Baca | Buku\nPagi",
            historyJson = """{"2026-12-22":[{"id":"main"}]}"""
        )
        assertEquals(14, DailyOsHelpers.calculateTrendPoints(listOf(h), 14, "2026-12-22").size)
        assertEquals(90, DailyOsHelpers.calculateTrendPoints(listOf(h), 90, "2026-12-22").size)
        val (_, weekMd) = DailyOsHelpers.buildSummaryMarkdown(listOf(h), emptyList(), "week", 0, "2026-12-22")
        assertTrue(weekMd.contains("Baca \\| Buku Pagi"))

        val todo = DailyOsTodoEntity(
            id = "t1",
            title = "Review bulanan",
            done = true,
            completedAt = "2026-12-20T10:00:00"
        )
        val (monthFile, monthMd) = DailyOsHelpers.buildSummaryMarkdown(listOf(h), listOf(todo), "month", 0, "2026-12-22")
        assertEquals("summary-bulanan_2026-12.md", monthFile)
        assertTrue(monthMd.contains("# Summary Bulanan — Desember 2026"))
        assertTrue(monthMd.contains("## 📈 Tren per Minggu"))
        assertTrue(monthMd.contains("Review bulanan"))
    }
}
