package com.ecosystemku.assistant.ui.apps.kronik

import com.ecosystemku.assistant.data.local.KronikDateMetaRow
import com.ecosystemku.assistant.data.local.KronikEntryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class KronikChaptersTest {

    @Test
    fun emptyEntriesProduceNoChapters() {
        assertTrue(KronikHelpers.groupEntriesIntoChapters(emptyList()).isEmpty())
    }

    @Test
    fun groupsEntriesByThreeMonthQuarterSequentiallyFromFirstEntry() {
        val entries = listOf(
            KronikEntryEntity(id = "e5", date = "2027-04-10", title = "Bab III Pertama"),
            KronikEntryEntity(id = "e3", date = "2026-09-15", title = "bangkitnya sang macan"),
            KronikEntryEntity(id = "e1", date = "2026-07-02", title = "malas oyy"),
            KronikEntryEntity(id = "e4", date = "2026-11-20", title = "Mulai Baru"),
            KronikEntryEntity(id = "e2", date = "2026-08-19", title = "hari hari monoton")
        )

        val chapters = KronikHelpers.groupEntriesIntoChapters(entries)
        assertEquals(3, chapters.size)

        assertEquals("2026-Q3", chapters[0].key)
        assertEquals("I", chapters[0].romanNumeral)
        assertEquals("Jul–Sep 2026", chapters[0].periodLabel)
        assertEquals(1, chapters[0].startPageNumber)
        assertEquals(listOf("e1", "e2", "e3"), chapters[0].entries.map { it.id })

        assertEquals("2026-Q4", chapters[1].key)
        assertEquals("II", chapters[1].romanNumeral)
        assertEquals("Okt–Des 2026", chapters[1].periodLabel)
        assertEquals(4, chapters[1].startPageNumber)
        assertEquals(listOf("e4"), chapters[1].entries.map { it.id })

        assertEquals("2027-Q2", chapters[2].key)
        assertEquals("III", chapters[2].romanNumeral)
        assertEquals("Apr–Jun 2027", chapters[2].periodLabel)
        assertEquals(5, chapters[2].startPageNumber)
        assertEquals(listOf("e5"), chapters[2].entries.map { it.id })
    }

    @Test
    fun fallsBackToCreatedAtAndFallbackDateWhenEntryDateInvalid() {
        val entries = listOf(
            KronikEntryEntity(
                id = "created_fallback",
                date = "invalid-date",
                createdAt = "2026-02-14T09:00:00Z",
                title = "Pakai createdAt"
            ),
            KronikEntryEntity(
                id = "default_fallback",
                date = "",
                createdAt = "",
                title = "Pakai fallbackDate"
            )
        )

        val chapters = KronikHelpers.groupEntriesIntoChapters(
            entries = entries,
            fallbackDate = LocalDate.of(2026, 12, 13)
        )
        assertEquals(2, chapters.size)
        assertEquals("Jan–Mar 2026", chapters[0].periodLabel)
        assertEquals("I", chapters[0].romanNumeral)
        assertEquals("Okt–Des 2026", chapters[1].periodLabel)
        assertEquals("II", chapters[1].romanNumeral)
    }

    @Test
    fun formatsRomanNumeralsAccurately() {
        assertEquals("I", KronikHelpers.toRomanNumeral(1))
        assertEquals("IV", KronikHelpers.toRomanNumeral(4))
        assertEquals("VI", KronikHelpers.toRomanNumeral(6))
        assertEquals("IX", KronikHelpers.toRomanNumeral(9))
        assertEquals("XIV", KronikHelpers.toRomanNumeral(14))
    }

    @Test
    fun computeGlobalQuarterWindow_preservesGlobalBabAndPageNumbersAndNeverSplitsOldPinnedQuarter() {
        // Review Focus #4: 2024-Q1(10), 2025-Q1..Q4(40 each = 160), 2026-Q1(50) => 220 entries, 6 quarters
        val meta = buildList {
            repeat(10) { add(KronikDateMetaRow("2024-02-10", "2024-02-10T08:00:00")) }
            listOf("2025-01-15", "2025-04-15", "2025-07-15", "2025-10-15").forEach { d ->
                repeat(40) { add(KronikDateMetaRow(d, "${d}T08:00:00")) }
            }
            repeat(50) { add(KronikDateMetaRow("2026-02-01", "2026-02-01T08:00:00")) }
        }
        val initial = KronikHelpers.computeGlobalQuarterWindow(meta, minEntries = 50, extraQuarters = 0)
        assertEquals("2026-01-01", initial.cutoffDate)
        assertEquals(6, initial.totalChapters)
        assertEquals(220, initial.totalPages)
        assertEquals(5, initial.startChapterIndex)
        assertEquals(171, initial.startPageNumber)
        assertTrue(initial.hasOlderQuarters)

        val expanded = KronikHelpers.computeGlobalQuarterWindow(meta, minEntries = 50, extraQuarters = 1)
        assertEquals("2025-10-01", expanded.cutoffDate)
        assertEquals(6, expanded.totalChapters)
        assertEquals(220, expanded.totalPages)
        assertEquals(4, expanded.startChapterIndex)
        assertEquals(131, expanded.startPageNumber)
        assertTrue(expanded.hasOlderQuarters)

        // Old pinned 2024-Q1 entry stays strictly in 2024-Q1; expanding through 2025-Q4 keeps 2026-Q1 as Bab VI / Hal. 171
        val oldPinned = KronikEntryEntity(id = "pin_old", date = "2024-02-10", title = "Pinned Lama", pinned = true)
        val loadedWindow = (1..40).map { i ->
            KronikEntryEntity(id = "q4_$i", date = "2025-10-15", title = "Q4 $i")
        } + (1..50).map { i ->
            KronikEntryEntity(id = "q1_$i", date = "2026-02-01", title = "Q1 $i")
        }
        assertFalse(loadedWindow.any { it.id == oldPinned.id })
        val expandedChapters = KronikHelpers.groupEntriesIntoChapters(
            entries = loadedWindow,
            startChapterIndex = expanded.startChapterIndex,
            startPageNumber = expanded.startPageNumber
        )
        assertEquals(2, expandedChapters.size)
        assertEquals("2025-Q4", expandedChapters[0].key)
        assertEquals("V", expandedChapters[0].romanNumeral)
        assertEquals(131, expandedChapters[0].startPageNumber)
        assertEquals("2026-Q1", expandedChapters[1].key)
        assertEquals("VI", expandedChapters[1].romanNumeral)
        assertEquals(171, expandedChapters[1].startPageNumber)
        assertEquals(220, expandedChapters[1].startPageNumber + expandedChapters[1].entries.size - 1)
    }

    @Test
    fun computeGlobalQuarterWindow_handlesEmptySingleQuarterAndBlankDateFallback() {
        val emptyPlan = KronikHelpers.computeGlobalQuarterWindow(emptyList())
        assertEquals("", emptyPlan.cutoffDate)
        assertEquals(0, emptyPlan.totalChapters)
        assertEquals(0, emptyPlan.totalPages)
        assertEquals(0, emptyPlan.startChapterIndex)
        assertEquals(1, emptyPlan.startPageNumber)
        assertFalse(emptyPlan.hasOlderQuarters)

        val singleQuarterPlan = KronikHelpers.computeGlobalQuarterWindow(
            allMeta = listOf(KronikDateMetaRow("2026-05-12", "2026-05-12T09:00:00Z")),
            minEntries = 200,
            extraQuarters = 0
        )
        assertEquals("2026-04-01", singleQuarterPlan.cutoffDate)
        assertEquals(1, singleQuarterPlan.totalChapters)
        assertEquals(1, singleQuarterPlan.totalPages)
        assertEquals(0, singleQuarterPlan.startChapterIndex)
        assertEquals(1, singleQuarterPlan.startPageNumber)
        assertFalse(singleQuarterPlan.hasOlderQuarters)

        val fallbackMeta = listOf(
            KronikDateMetaRow("", "2026-02-14T09:00:00Z"),
            KronikDateMetaRow("invalid", "")
        )
        val plan = KronikHelpers.computeGlobalQuarterWindow(
            allMeta = fallbackMeta,
            minEntries = 200,
            extraQuarters = 3,
            fallbackDate = LocalDate.of(2026, 12, 13)
        )
        assertEquals("2026-01-01", plan.cutoffDate)
        assertEquals(2, plan.totalChapters)
        assertEquals(2, plan.totalPages)
        assertEquals(0, plan.startChapterIndex)
        assertEquals(1, plan.startPageNumber)
        assertFalse(plan.hasOlderQuarters)
    }

    @Test
    fun groupEntriesIntoChapters_appliesStartChapterIndexAndStartPageNumber() {
        val q1 = listOf(KronikEntryEntity(id = "a", date = "2026-02-01", title = "T1"))
        val chapters = KronikHelpers.groupEntriesIntoChapters(q1, startChapterIndex = 5, startPageNumber = 171)
        assertEquals(1, chapters.size)
        assertEquals("VI", chapters[0].romanNumeral)
        assertEquals(171, chapters[0].startPageNumber)
    }
}
