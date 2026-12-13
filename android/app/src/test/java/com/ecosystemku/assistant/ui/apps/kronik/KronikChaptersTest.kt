package com.ecosystemku.assistant.ui.apps.kronik

import com.ecosystemku.assistant.data.local.KronikEntryEntity
import org.junit.Assert.assertEquals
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
        assertEquals("IX", KronikHelpers.toRomanNumeral(9))
        assertEquals("XIV", KronikHelpers.toRomanNumeral(14))
    }
}
